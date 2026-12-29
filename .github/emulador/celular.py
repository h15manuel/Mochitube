"""Celular simulado de Mochy Music, para probar la tele. Uso:
 mochy_sim.py vincular IP CODIGO | now | play [i] [pausada] | control accion [json] | jump i | next | falso | repetido | rafaga | hola SEG"""
import sys,json,os,time,hmac,hashlib,secrets,http.client,threading,base64,uuid
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from urllib.parse import urlsplit,parse_qsl
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives import serialization as S
F=os.environ.get('SIM','sim.json'); PUERTO=47899
e=json.load(open(F)) if os.path.exists(F) else {'id':str(uuid.uuid4())}
def guardar(): open(F,'w').write(json.dumps(e)); os.chmod(F,0o600)
def firma(clave,m,ruta,q,hora,n,b): 
    c='&'.join(f'{k}={v}' for k,v in sorted(q.items()) if k not in 'des')
    return hmac.new(clave.encode(),'\n'.join([m,ruta,c,str(hora),n,hashlib.sha256(b).hexdigest()]).encode(),hashlib.sha256).hexdigest()
def pedir(ruta,cuerpo=None,puerto=47803,firmar=True,cab=None,clave=None):
    m='GET' if cuerpo is None else 'POST'; b=b'' if cuerpo is None else json.dumps(cuerpo).encode(); h={}
    if firmar:
        hora=int(time.time()*1000); n=secrets.token_hex(12); h['X-Mochy-Auth']=f"v2 {e['id']} {hora} {n} {firma(clave or e['clave'],m,ruta,{},hora,n,b)}"
    if cab: h=cab
    c=http.client.HTTPConnection(e['ip'],puerto,timeout=8); c.request(m,ruta,b or None,h); r=c.getresponse(); t=r.read().decode(); c.close()
    return r.status,dict(r.getheaders()),t,h
import struct
_n=8000*2*240; SILENCIO=b'RIFF'+struct.pack('<I',36+_n)+b'WAVEfmt '+struct.pack('<IHHIIHH',16,1,1,8000,16000,2,16)+b'data'+struct.pack('<I',_n)+bytes(_n)
def cancion(i,t,a,d,canal=None): return {'id':i,'title':t,'duration':d,'thumbnailUrl':f'https://i.ytimg.com/vi/{i}/hqdefault.jpg','explicit':False,'artists':[{'id':canal,'name':a}]}
try: import urllib.request; DISCO=json.load(urllib.request.urlopen('https://itunes.apple.com/search?term=soda+stereo+cancion+animal&entity=album&limit=1',timeout=10))['results'][0]['artworkUrl100'].replace('100x100','600x600')
except Exception: DISCO='https://i.ytimg.com/vi/T_FkEw27XJ0/hqdefault.jpg'
CANCIONES=[cancion('5qZQEq_C3vc','Numb','Linkin Park',185,'UCxgN32UVVztKAQd2HkXzBtw'),dict(cancion('T_FkEw27XJ0','De Música Ligera','Soda Stereo',211),thumbnailUrl=DISCO),cancion('ZRtdQ81jPUQ','アイドル','YOASOBI',213),cancion('abcdefghijk','Canción que nadie tiene','Zzyx Qwv',180),cancion('fJ9rUzIMcZQ','Bohemian Rhapsody','Queen',355)]
class H(BaseHTTPRequestHandler):
    def log_message(self,*a): pass
    def do_GET(self):
        u=urlsplit(self.path); q=dict(parse_qsl(u.query)); p=(self.headers.get('X-Mochy-Auth') or '').split(' ')
        ok=len(p)==5 and p[1]==e.get('tele') and firma(e['clave'],self.command,u.path,q,p[2],p[3],b'')==p[4]
        if u.path.startswith('/file/') and q.get('d')==e.get('tele') and int(q.get('e','0'))>time.time()*1000 and firma(e['clave'],'GET',u.path,{},q['e'],'',b'')==q.get('s'):
            print(time.strftime('%T'),'archivo, enlace firmado BIEN',self.headers.get('Range'),flush=True)
            # Un silencio del largo de la canción: aquí YouTube no deja sonar nada, y la letra necesita que el tiempo avance.
            r=self.headers.get('Range') or ''; i=int((r.replace('bytes=','').split('-') or ['0'])[0] or 0); w=SILENCIO[i:]
            self.send_response(206 if r else 200); self.send_header('Content-Length',str(len(w))); self.send_header('Content-Range',f'bytes {i}-{len(SILENCIO)-1}/{len(SILENCIO)}'); self.end_headers()
            try: self.wfile.write(w)
            except OSError: pass
            return
        print(time.strftime('%T'),self.command,u.path,q,'firma','BIEN' if ok else 'MAL',flush=True)
        b=json.dumps({'id':e['id'],'name':'Celular simulado','kind':'phone','protocol':2,'mirror':True,'stream':True}).encode()
        self.send_response(200 if ok else 401); self.send_header('Content-Length',str(len(b))); self.end_headers(); self.wfile.write(b)
def _post(self):
    u=urlsplit(self.path); b=self.rfile.read(int(self.headers.get('Content-Length') or 0)); p=(self.headers.get('X-Mochy-Auth') or '').split(' ')
    ok=len(p)==5 and firma(e['clave'],'POST',u.path,{},p[2],p[3],b)==p[4]; print(time.strftime('%T'),'POST',u.path,'firma','BIEN' if ok else 'MAL',b.decode()[:400],flush=True)
    self.send_response(200 if ok else 401); self.send_header('Content-Length','2'); self.end_headers(); self.wfile.write(b'{}')
H.do_POST=_post
def corto(t):
    try: j=json.loads(t)
    except Exception: return t[:200]
    if 'upNext' in j: j['upNext']=[x['song']['title'] for x in j['upNext']]; j['song']=(j.get('song') or {}).get('title')
    if 'songs' in j: j['songs']=len(j['songs'])
    return json.dumps(j,ensure_ascii=False)
a=sys.argv[1:]; q=a[0]
if q=='vincular':
    e['ip']=a[1]; k=ec.generate_private_key(ec.SECP256R1()); pub=base64.b64encode(k.public_key().public_bytes(S.Encoding.DER,S.PublicFormat.SubjectPublicKeyInfo)).decode()
    print(pedir('/pair/hello',None,47802,False)[:1],pedir('/pair/hello',None,47802,False)[2])
    r=pedir('/pair',{'code':a[2],'phoneId':e['id'],'phoneName':'Celular simulado','kind':'phone','port':PUERTO,'pub':pub,'protocol':2},47802,False); print(r[0],r[2][:80])
    if r[0]==200:
        j=json.loads(r[2]); s=k.exchange(ec.ECDH(),S.load_der_public_key(base64.b64decode(j['pub']))); d=hashlib.sha256(b'mochy-link-v2'+s+a[2].encode())
        for i in sorted([e['id'],j['tvId']]): d.update(i.encode())
        e['clave']=d.hexdigest(); e['tele']=j['tvId']; guardar(); print('vinculado')
elif q=='hola':
    s=ThreadingHTTPServer(('0.0.0.0',PUERTO),H); threading.Thread(target=s.serve_forever,daemon=True).start(); time.sleep(float(a[1]))
elif q=='now': r=pedir('/now'); print(r[0],corto(r[2]))
elif q=='play': r=pedir('/play',{'songs':CANCIONES,'index':int(a[1]) if len(a)>1 else 0,'position':0,'title':'Prueba','paused':len(a)>2}); print(r[0],r[2])
elif q=='control': r=pedir('/control',dict(json.loads(a[2]) if len(a)>2 else {},action=a[1])); print(r[0],r[2])
elif q=='jump': r=pedir('/jump',{'index':int(a[1])}); print(r[0])
elif q=='next': r=pedir('/next',{'songs':[CANCIONES[1]]}); print(r[0])
elif q=='falso': print('sin firma',pedir('/now',firmar=False)[0],'clave mala',pedir('/now',clave='00'*32)[0])
elif q=='repetido': r=pedir('/now'); print('bueno',r[0],'copia',pedir('/now',cab=r[3])[0])
elif q=='desvincular': os.path.exists(F) and os.rename(F,F+'.viejo')
