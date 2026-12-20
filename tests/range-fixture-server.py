from http.server import ThreadingHTTPServer,BaseHTTPRequestHandler
from pathlib import Path
import re,time
root=Path(__file__).resolve().parent
class Handler(BaseHTTPRequestHandler):
    protocol_version="HTTP/1.1"
    def log_message(self,*a):pass
    def do_GET(self):
        key=self.path.strip("/")
        if key not in ("v.mp4","a.m4a"):return self.send_error(404)
        raw=self.headers.get('Range','')
        m=re.fullmatch(r'bytes=(\d+)-(\d*)',raw)
        code=206 if m else 200
        if not (m and m[2]) and (root/'strict').exists():code=403
        print(time.strftime("%T"),key,raw or 'none',code,"ref="+str(self.headers.get('Referer')),flush=True)
        if code==403: return self.send_error(403)
        data=(root/'media'/key).read_bytes()
        a,b=0,len(data)-1
        if m:a,b=int(m[1]),min(b,int(m[2] or b))
        if a>b:return self.send_error(416)
        self.send_response(code);self.send_header('Content-Type',('video' if key[0]=='v' else 'audio')+'/mp4')
        self.send_header('Accept-Ranges','bytes')
        if m:self.send_header('Content-Range',f'bytes {a}-{b}/{len(data)}')
        self.send_header('Content-Length',str(b-a+1));self.end_headers()
        try:self.wfile.write(data[a:b+1])
        except (ConnectionError,BrokenPipeError):pass
ThreadingHTTPServer(('127.0.0.1',18887),Handler).serve_forever()
