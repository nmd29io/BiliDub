#!/usr/bin/env python3
"""Observe the official public player without replaying credentials or altering app code."""
import json, sys, re
from urllib.parse import urlsplit, parse_qs
from playwright.sync_api import sync_playwright
VIDEOS=["BV1eCnQ64E2W","BV1R9UGzeEHG"]
HEADER_NAMES={"referer","origin","user-agent","accept","range","accept-encoding","sec-fetch-site","sec-fetch-mode","sec-fetch-dest","sec-ch-ua","sec-ch-ua-mobile","sec-ch-ua-platform"}
QUERY_SAFE={"qn","fnval","fnver","fourk","platform","otype","try_look","from_client","web_location","drm_tech_type"}
def kind(url):
    u=urlsplit(url); h=u.hostname or ""
    if h=="api.bilibili.com" and (u.path.endswith("/playurl") or u.path.endswith("/nav") or u.path.endswith("/view")):return "api"
    if h.endswith((".bilivideo.com",".bilivideo.cn",".bilivideo.net")) or (h.startswith("upos-") and h.endswith(".akamaized.net")):return "cdn"
    return ""
def heads(req):
    try:h=req.all_headers()
    except Exception:h=req.headers
    return {k:(v if k in HEADER_NAMES else "present") for k,v in h.items() if k in HEADER_NAMES or k in ("cookie","authorization")}
def extract(j,source):
    if not isinstance(j,dict):return None
    d=j.get("data") or j.get("result") or {}
    if not isinstance(d,dict):d={}
    return {"origin":source,"code":j.get("code"),"quality":d.get("quality"),"dash":d.get("dash")}
def capture(path):
    entries=[]
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=True)
        print("Chromium "+browser.version,flush=True)
        for bv in VIDEOS:
            # Official website, standard desktop Chromium context, no user credentials.
            context=browser.new_context()
            page=context.new_page()
            row={"id":bv,"events":[],"payloads":[]}
            responses=[]
            def response(r):
                if kind(r.url) and len(responses)<100:responses.append(r)
            page.on("response",response)
            try:
                r=page.goto("https://www.bilibili.com/video/"+bv+"/",wait_until="domcontentloaded",timeout=25000)
                row["page_status"]=r.status if r else 0
                if row["page_status"] in (401,403,412,429):
                    print(f"Official {bv}: page HTTP {row['page_status']}; no further playback attempt",flush=True)
                else:
                    page.wait_for_timeout(3500)
                    row["video_elements"]=page.locator("video").count()
                    # Ordinary playback action on the official page, if a video element exists.
                    if row["video_elements"]:
                        try:page.locator("video").first.click(timeout=2000)
                        except Exception:pass
                        try:page.evaluate("""() => {const v=document.querySelector('video');if(v){v.muted=true;v.play().catch(()=>{});}}""")
                        except Exception:pass
                    page.wait_for_timeout(6000)
                    try:
                        row["video_state"]=page.evaluate("""() => { const v=document.querySelector('video');return v?{readyState:v.readyState,paused:v.paused,currentTime:v.currentTime,duration:Number.isFinite(v.duration)?v.duration:0}:null;}""")
                        inline=page.evaluate("() => window.__playinfo__ || null")
                        it=extract(inline,"inline-player")
                        if it and it.get("dash"):row["payloads"].append(it)
                    except Exception:pass
            except Exception as e:row["error"]=type(e).__name__
            for r in responses:
                try:
                    req=r.request
                    row["events"].append({"url":r.url,"status":r.status,"headers":heads(req),"method":req.method})
                    if urlsplit(r.url).path.endswith("/playurl") and r.status==200:
                        try:
                            item=extract(r.json(),"network-playurl")
                            if item:row["payloads"].append(item)
                        except Exception:pass
                except Exception:pass
            print(f"Official {bv}: page={row.get('page_status')} videoElements={row.get('video_elements',0)} state={row.get('video_state')} requests={len(row['events'])} payloads={len(row['payloads'])} error={row.get('error','none')}",flush=True)
            entries.append(row)
            context.close()
        browser.close()
    with open(path,"w") as f:json.dump(entries,f)
def safe_headers(h):
    o={}
    for k,v in h.items():
        if k in ("referer","origin"):
            u=urlsplit(v);o[k]=u.scheme+"://"+u.netloc+u.path
        elif k in ("cookie","authorization"):o[k]="present"
        elif k in HEADER_NAMES:o[k]=v[:250]
    return o
def url_info(url):
    u=urlsplit(url);q=parse_qs(u.query,keep_blank_values=True)
    vals={k:v[0] for k,v in q.items() if k in QUERY_SAFE and re.fullmatch(r"[A-Za-z0-9_.-]{1,32}",v[0])}
    return {"scheme":u.scheme,"host":u.hostname,"path":u.path if kind(url)=="api" else "<redacted media path>","extension":u.path.rsplit(".",1)[-1] if u.path.rsplit(".",1)[-1] in ("m4s","mp4","flv") else None,"query_keys":sorted(q),"safe_values":vals}
def choose(payloads):
    for p in payloads:
        if isinstance(p.get("dash"),dict):return p
    return None
def stream_url(v):
    return v.get("baseUrl") or v.get("base_url") or v.get("url") or ""
def best(p,typ,target=32):
    if not p:return None
    rows=p["dash"].get(typ) or []
    if typ=="video":rows=[v for v in rows if v.get("id")==target]
    if not rows:return None
    return max(rows,key=lambda v:(str(v.get("codecs","")).startswith("avc") if typ=="video" else True,v.get("bandwidth",0) if typ=="audio" else -v.get("bandwidth",0)))
def summary_payload(which,row):
    for p in row.get("payloads",[]):
        d=p.get("dash") or {}
        print(which+" DASH "+json.dumps({"source":p.get("origin"),"code":p.get("code"),"quality":p.get("quality"),"video_qn":sorted(set(v.get("id",0) for v in (d.get("video") or []))),"audio_ids":sorted(set(v.get("id",0) for v in (d.get("audio") or [])))}))
    # Deduplicate repeated segments by host/status/headers; retain differences.
    seen=set()
    for e in row.get("events",[]):
        info=url_info(e["url"])
        h=safe_headers(e.get("headers",{}))
        unique=json.dumps([kind(e["url"]),info,e["status"],h],sort_keys=True)
        if unique in seen:continue
        seen.add(unique)
        print(which+" REQUEST "+json.dumps({"kind":kind(e["url"]),"status":e["status"],"protocol":e.get("protocol"),"url":info,"headers":h},ensure_ascii=False))
def report(browser_path,app_path):
    with open(browser_path) as f:web={v["id"]:v for v in json.load(f)}
    with open(app_path) as f:native={v["id"]:v for v in json.load(f)}
    compared=0
    for bv in VIDEOS:
        print("\nCOMPARE "+bv)
        b=web.get(bv,{})
        a=native.get(bv,{})
        print("Official page state:",b.get("page_status"),b.get("video_state"),b.get("error"))
        print("Native result:",a.get("error","OK" if a.get("selected") else "missing"))
        summary_payload("WEB",b);summary_payload("APP",a)
        w=choose(b.get("payloads",[])); n=choose(a.get("payloads",[]))
        for typ in ("video","audio"):
            x=best(w,typ);y=best(n,typ)
            if not x or not y:
                print("URL DIFF "+typ+": not comparable (missing same-quality representation)")
                continue
            xu=stream_url(x);yu=stream_url(y)
            if not xu or not yu:continue
            u,v=urlsplit(xu),urlsplit(yu)
            k,l=set(parse_qs(u.query,keep_blank_values=True)),set(parse_qs(v.query,keep_blank_values=True))
            print("URL DIFF "+typ+" "+json.dumps({"web":url_info(xu),"app":url_info(yu),"same_host":u.hostname==v.hostname,"same_path":u.path==v.path,"same_exact_url":xu==yu,"web_only_query":sorted(k-l),"app_only_query":sorted(l-k),"web_codec":x.get("codecs"),"app_codec":y.get("codecs"),"web_bandwidth":x.get("bandwidth"),"app_bandwidth":y.get("bandwidth")}))
            compared+=1
    print("SUMMARY comparable representations="+str(compared))
    if not compared:sys.exit(2)
if __name__=="__main__":
    if sys.argv[1]=="capture":capture(sys.argv[2])
    else:report(sys.argv[2],sys.argv[3])
