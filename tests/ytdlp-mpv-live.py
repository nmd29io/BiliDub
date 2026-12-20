#!/usr/bin/env python3
"""Test actual headless MPV playback with the bundled ytdl hook, public guest only."""
import json, os, re, shutil, socket, subprocess, sys, tempfile, time
VIDEOS=["BV1eCnQ64E2W","BV1R9UGzeEHG","BV17pUaztECL","BV1cD7a6gEAS"]
FMT="bestvideo*[height<=480]+bestaudio/best[height<=480]"
def prop(path,name):
    try:
        with socket.socket(socket.AF_UNIX,socket.SOCK_STREAM) as s:
            s.settimeout(.7);s.connect(path)
            s.sendall((json.dumps({"command":["get_property",name],"request_id":1})+"\n").encode())
            with s.makefile("rb") as f:
                for _ in range(12):
                    line=f.readline()
                    if not line:break
                    data=json.loads(line)
                    if data.get("request_id")==1:return data.get("data")
    except (ValueError,OSError):pass
    return None
def classify(raw):
    # Do not print the original log, it can contain signed CDN URLs.
    codes=sorted(set(re.findall(r"(?i)(?:HTTP(?: error| status| response)?[ :]+|server returned )([45][0-9]{2})\b",raw)))
    lower=raw.lower()
    categories=[]
    if "403" in codes: categories.append("HTTP403")
    if "412" in codes: categories.append("HTTP412")
    if "429" in codes: categories.append("HTTP429")
    if "567" in codes: categories.append("HTTP567")
    if "certificate" in lower or "ssl certificate" in lower:categories.append("certificate")
    if "timed out" in lower or "connection timeout" in lower:categories.append("timeout")
    if "youtube-dl failed" in lower or "yt-dlp failed" in lower or "youtube-dl error" in lower:categories.append("extractor-failed")
    if "no video formats" in lower or "requested format is not available" in lower:categories.append("format-unavailable")
    if "login" in lower and "required" in lower:categories.append("login-required")
    if "failed to open" in lower or "error opening" in lower:categories.append("open-failed")
    if "executable not found" in lower or "could not find youtube-dl" in lower:categories.append("extractor-not-found")
    return codes,categories
def trial(bv):
    with tempfile.TemporaryDirectory(prefix="bilidub-ytdlp-") as tmp:
        ipc=os.path.join(tmp,"socket")
        log=os.path.join(tmp,"private.log")
        url="https://www.bilibili.com/video/"+bv+"/"
        cmd=["mpv","--no-config","--vo=null","--ao=null","--force-window=no","--idle=no","--no-resume-playback",
             "--ytdl=yes","--script-opts=ytdl_hook-try_ytdl_first=yes,ytdl_hook-ytdl_path="+shutil.which("yt-dlp"),
             "--ytdl-raw-options=no-playlist=,socket-timeout=10,retries=0,extractor-retries=0",
             "--ytdl-format="+FMT,"--network-timeout=8","--length=6",
             "--input-ipc-server="+ipc,"--msg-level=all=warn,ytdl_hook=debug","--log-file="+log,url]
        start=time.monotonic(); best=0; width=height=rate=0; duration=None; hook_path=False
        with subprocess.Popen(cmd,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL) as proc:
            while time.monotonic()-start<40:
                if proc.poll() is not None:break
                pos=prop(ipc,"time-pos")
                w=prop(ipc,"video-params/w")
                h=prop(ipc,"video-params/h")
                a=prop(ipc,"audio-params/samplerate")
                d=prop(ipc,"duration")
                hook=prop(ipc,"user-data/mpv/ytdl/path")
                hook_path=hook_path or bool(hook)
                if isinstance(w,int):width=max(width,w)
                if isinstance(h,int):height=max(height,h)
                if isinstance(a,int):rate=max(rate,a)
                if isinstance(d,(float,int)):duration=d
                if isinstance(pos,(float,int)):best=max(best,pos)
                # Playback requires clock advancement plus initialized video AND audio.
                if best>=3 and width>0 and height>0 and rate>0:break
                time.sleep(.2)
            exitcode=proc.poll()
            if exitcode is None:
                proc.terminate()
                try:proc.wait(timeout=3)
                except subprocess.TimeoutExpired:proc.kill();proc.wait()
        raw=open(log,errors="replace").read() if os.path.isfile(log) else ""
        codes,causes=classify(raw)
        hook_seen=hook_path or "ytdl_hook" in raw
        ok=best>=3 and width>0 and height>0 and rate>0
        result={"bvid":bv,"pass":ok,"position_s":round(best,2),"width":width,"height":height,
                "audio_sample_rate":rate,"duration":duration,"hook_observed":hook_seen,
                "http_codes":codes,"categories":causes,"natural_exit":exitcode,"elapsed_s":round(time.monotonic()-start,1)}
        print("RESULT "+json.dumps(result),flush=True)
        return ok

def standalone():
    bv=VIDEOS[0]
    cmd=["yt-dlp","--ignore-config","--no-playlist","--skip-download","--dump-single-json","--socket-timeout","10","--retries","0","--extractor-retries","0","--format",FMT,"https://www.bilibili.com/video/"+bv+"/"]
    try:
        result=subprocess.run(cmd,capture_output=True,text=True,timeout=35)
        codes,categories=classify(result.stderr)
        out={"bvid":bv,"exit":result.returncode,"http_codes":codes,"categories":categories}
        if result.returncode==0:
            j=json.loads(result.stdout)
            out.update({"format_count":len(j.get("formats") or []),"requested_formats":len(j.get("requested_formats") or []),"extractor":j.get("extractor_key")})
        print("STANDALONE "+json.dumps(out),flush=True)
    except (ValueError,subprocess.TimeoutExpired) as e:
        print("STANDALONE exception="+type(e).__name__,flush=True)

def main():
    if not shutil.which("yt-dlp") or not shutil.which("mpv"):sys.exit("Missing runtime")
    if len(sys.argv)>1 and sys.argv[1]=="--standalone":standalone();return
    print("Guest format selection "+FMT,flush=True)
    success=sum(trial(bv) for bv in VIDEOS)
    print(f"SUMMARY verified playback {success}/{len(VIDEOS)}",flush=True)
    if success!=len(VIDEOS):sys.exit(1)
if __name__=="__main__":main()
