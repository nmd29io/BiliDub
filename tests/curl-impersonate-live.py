#!/usr/bin/env python3
"""Paired public-guest connectivity test; never log signed URLs or credentials."""
from contextlib import closing
import hashlib
import json
import subprocess
import sys
import time
from urllib.parse import urlsplit, urlencode, quote
from curl_cffi import requests

CA=sys.argv[1]
UA_API="Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
UA_MPV="Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36"
REF="https://www.bilibili.com/"
API="https://api.bilibili.com"
MODES={"plain":None,"chrome131_android":"chrome131_android"}
VIDEOS=["BV1eCnQ64E2W","BV1R9UGzeEHG","BV17pUaztECL","BV1AFC4zgE9b"]
Q=32
ORDER=[46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13,37,48,7,16,24,55,40,61,26,17,0,1,60,51,30,4,22,25,54,21,56,59,6,63,57,62,11,36,20,34,44,52]
def get(url, mode, headers, session=None, **kw):
    return (session.get if session else requests.get)(url, impersonate=MODES[mode], default_headers=False,
                        headers=headers, verify=CA, allow_redirects=False,
                        timeout=10, **kw)
def api(path, mode, params=None, ua=UA_API):
    try:
        with closing(get(API+path,mode,{"User-Agent":ua,"Referer":REF,"Accept":"application/json"},params=params)) as r:
            try: j=r.json()
            except ValueError: j={}
            print(f"API {mode} {path} HTTP={r.status_code} code={j.get('code','non-json')}",flush=True)
            if r.status_code!=200 or not isinstance(j,dict):return {}
            return j
    except Exception as e:
        print(f"API {mode} {path} exception={type(e).__name__} code={getattr(e,'code','')}",flush=True)
        return {}
def wbi(params, nav):
    try:
        images=nav["data"]["wbi_img"]
        pair="".join(urlsplit(images[k]).path.rsplit("/",1)[-1].split(".")[0] for k in ("img_url","sub_url"))
        if len(pair)!=64 or any(c not in "0123456789abcdefABCDEF" for c in pair):return None
        key="".join(pair[i] for i in ORDER)[:32]
        values={k:"".join(c for c in str(v) if c not in "!'()*") for k,v in params.items()}
        values["wts"]=str(int(time.time()))
        values=dict(sorted(values.items()))
        values["w_rid"]=hashlib.md5((urlencode(values,quote_via=quote,safe="~")+key).encode()).hexdigest()
        return values
    except (KeyError,TypeError,IndexError):return None
def data(j):
    return j.get("data") if j.get("code")==0 and isinstance(j.get("data"),dict) else None
def cdn_url(row):
    u=row.get("baseUrl") or row.get("base_url") or row.get("url") or ""
    if u.startswith("http://"):u="https://"+u[7:]
    h=urlsplit(u)
    host=h.hostname or ""
    allowed=host.endswith((".bilivideo.com",".bilivideo.cn",".bilivideo.net",".hdslb.com",".biliapi.net")) or (host.startswith("upos-") and host.endswith(".akamaized.net"))
    return u if h.scheme=="https" and allowed and not h.username and not h.password and h.port in (None,443) and not h.fragment else ""
def pick(d):
    if not d or d.get("is_drm") or d.get("is_preview"):return {}
    dash=d.get("dash") or {}
    cap=min(Q,d.get("quality") or Q)
    vv=[v for v in dash.get("video",[]) if 0<v.get("id",0)<=cap and cdn_url(v)]
    aa=[a for a in dash.get("audio",[]) if cdn_url(a)]
    if not vv or not aa:return {}
    v=max(vv,key=lambda v:(v["id"],str(v.get("codecs","")).startswith("avc"),-v.get("bandwidth",0)))
    a=max(aa,key=lambda a:a.get("bandwidth",0))
    return {"video":cdn_url(v),"audio":cdn_url(a),"qn":v["id"]}
def probe_cffi(url,mode):
    try:
        # Same URL, same explicit headers, same CA, no cookie, no redirection.
        # The only requested difference between these two calls is impersonate.
        with requests.Session() as session:
            with closing(get(url,mode,{"User-Agent":UA_MPV,"Referer":REF,"Range":"bytes=0-1048575"},session=session,stream=True)) as r:
                return (r.status_code, "verified", str(r.headers.get("content-range","")).startswith("bytes "))
    except Exception as e:
        return (0, f"{type(e).__name__}:{getattr(e,'code','')}", False)
def probe_system(url):
    try:
        p=subprocess.run(["curl","-s","--range","0-1048575","--max-filesize","2097152","--connect-timeout","5","--max-time","10","--cacert",CA,"--user-agent",UA_MPV,"--referer",REF,"--output","/dev/null","--write-out","%{http_code} %{ssl_verify_result}",url],capture_output=True,text=True,timeout=13)
        out=p.stdout.strip().split()
        return (int(out[0]) if len(out)==2 and out[0].isdigit() else 0, f"verify={out[1] if len(out)==2 else '?'} exit={p.returncode}")
    except Exception as e:return (0,type(e).__name__)
def main():
    pairs=[]
    for bv in VIDEOS:
        print(f"\nVIDEO {bv} guest requestedQN={Q}",flush=True)
        views={m:data(api("/x/web-interface/view",m,{"bvid":bv})) for m in MODES}
        view=views["plain"] or views["chrome131_android"]
        if not view: print("SKIP no public metadata",flush=True);continue
        parts=view.get("pages") or [{}]
        cid=parts[0].get("cid") or view.get("cid")
        if not cid: print("SKIP no cid",flush=True);continue
        p={"bvid":bv,"cid":cid,"qn":Q,"fnver":0,"fnval":16,"fourk":0}
        results={}
        for mode in MODES:
            nav=api("/x/web-interface/nav",mode)
            signed=wbi(p,nav)
            if signed:
                results[("wbi",mode)]=pick(data(api("/x/player/wbi/playurl",mode,signed)))
            else: print(f"API {mode} WBI skipped: no public key",flush=True)
            results[("legacy",mode)]=pick(data(api("/x/player/playurl",mode,p,ua="VoiceBridge/0.2.19")))
        # Prefer the ordinary WBI/legacy response when available. If not, record
        # which response supplied the URLs. Never request above guest qn.
        chosen=None
        for key in (("wbi","plain"),("legacy","plain"),("wbi","chrome131_android"),("legacy","chrome131_android")):
            if results.get(key):
                chosen=results[key]
                print(f"CDN source API={key[0]} transport={key[1]} qn={chosen['qn']}",flush=True)
                break
        if not chosen:print("SKIP no eligible public DASH URLs",flush=True);continue
        for kind in ("video","audio"):
            url=chosen[kind]
            # Paired requests use byte-identical signed URL within seconds.
            a=probe_cffi(url,"plain")
            b=probe_cffi(url,"chrome131_android")
            c=probe_system(url)
            print(f"CDN {kind} host={urlsplit(url).hostname} plain={a} impersonate={b} system_curl={c}",flush=True)
            pairs.append((a[0],b[0],c[0]))
    summary={"pairs":len(pairs),"plain_403_impersonate_206":sum(a==403 and b==206 for a,b,c in pairs),"system_403_impersonate_206":sum(c==403 and b==206 for a,b,c in pairs),"both_403":sum(a==403 and b==403 for a,b,c in pairs),"both_206":sum(a==206 and b==206 for a,b,c in pairs),"impersonate_206":sum(b==206 for a,b,c in pairs)}
    print("SUMMARY "+json.dumps(summary),flush=True)
    # Do not mark a successful execution as evidence of a successful media request.
    if not pairs:sys.exit(2)
if __name__=="__main__":main()
