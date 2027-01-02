"""Celular simulado de Mochi Tube. Uso: tubo.py vincular | abrir ID [ms] [short] | orden JSON | estado | extrano"""
import sys,os,json,socket,struct,hashlib,hmac,secrets,time
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives import serialization as S
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
F='tubo.json'; e=json.load(open(F)) if os.path.exists(F) else {'id':secrets.token_hex(8)}
class Dentro:
    """Conecta desde la propia tele (con su nc), sin el túnel del emulador, que se pierde al reiniciar."""
    def __init__(s,ip,p): import subprocess; s.p=subprocess.Popen(['adb','shell','-T',f'nc {ip} {p}'],stdin=-1,stdout=-1,bufsize=0)
    def settimeout(s,t): s.t=t
    def recv(s,n):
        import select
        if not select.select([s.p.stdout],[],[],20)[0]: raise TimeoutError('nada')
        return os.read(s.p.stdout.fileno(),n)
    def sendall(s,b): s.p.stdin.write(b)
class Con:
    def __init__(s,ip='127.0.0.1',p=47821):
        s.s=Dentro(os.environ['DENTRO'],p) if os.environ.get('DENTRO') else socket.create_connection((ip,p),6); s.s.settimeout(70); s.d=hashlib.sha256(); s.n=[0,0]
    def leer(s,n):
        b=b''
        while len(b)<n:
            x=s.s.recv(n-len(b))
            if not x: raise EOFError('cortó')
            b+=x
        return b
    def anota(s,b): s.d.update(struct.pack('>I',len(b))+b)
    def decir(s,*l):
        for b in l: s.s.sendall(struct.pack('>H',len(b))+b); s.anota(b)
    def oir(s): b=s.leer(struct.unpack('>H',s.leer(2))[0]); s.anota(b); return b
    def resp(s):
        r=s.leer(1)[0]
        if r: raise SystemExit(f'rechazado {r}')
    def canal(s,prk): s.prk=prk; s.ks=s.der('ida'); s.ke=s.der('vuelta')
    def der(s,p): return hmac.new(s.prk,f'mochi tube {p}'.encode()+b'\x01',hashlib.sha256).digest()
    def mandar(s,o):
        b=o if isinstance(o,bytes) else json.dumps(o).encode(); c=AESGCM(s.ks).encrypt(struct.pack('>IQ',0,s.n[0]),b,None); s.n[0]+=1; s.s.sendall(struct.pack('>I',len(c))+c)
    def recibir(s): c=s.leer(struct.unpack('>I',s.leer(4))[0]); b=AESGCM(s.ke).decrypt(struct.pack('>IQ',0,s.n[1]),c,None); s.n[1]+=1; return b
k=ec.generate_private_key(ec.SECP256R1()); pub=k.public_key().public_bytes(S.Encoding.DER,S.PublicFormat.SubjectPublicKeyInfo)
def sec(x): return k.exchange(ec.ECDH(),S.load_der_public_key(x))
def llamar(clave=None):
    c=Con(); c.s.sendall(struct.pack('>IB',0x4D545531,1)); c.decir(e['id'].encode(),secrets.token_bytes(32),pub); c.resp(); c.oir(); c.oir(); x=c.oir()
    c.canal(hmac.new(c.d.digest(),(clave or bytes.fromhex(e['clave']))+sec(x),hashlib.sha256).digest()); return c
def corto(j): return json.dumps({k:j.get(k) for k in ('id','t','sonando','listo','vista','error','pedido')},ensure_ascii=False)
a=sys.argv[1:]; q=a[0]
if q=='vincular':
    c=Con(); n=secrets.token_bytes(32); c.s.sendall(struct.pack('>IB',0x4D545531,2)); c.decir(e['id'].encode(),hashlib.sha256(n+pub).digest()); c.resp()
    c.oir(); c.oir(); x=c.oir(); c.decir(n,pub); c.canal(hmac.new(c.d.digest(),sec(x),hashlib.sha256).digest())
    print('número',(struct.unpack('>Q',c.der('numero')[:8])[0]>>1)%1000000,flush=True)
    c.mandar({'nombre':'Celular de prueba','tele':False}); print(c.recibir().decode()[:60],flush=True); c.mandar(b'\x01')
    if c.recibir()==b'\x01': e['clave']=c.der('vinculo').hex(); json.dump(e,open(F,'w')); print('vinculado')
    else: print('dijo que no')
elif q=='extrano':
    try: c=llamar(secrets.token_bytes(32)); c.mandar({'c':'sonar','si':True}); c.recibir(); print('ENTRÓ')
    except Exception as x: print('rechazado',type(x).__name__)
elif q=='cuenta-unir':
    c=llamar(); c.mandar({'c':'cuenta','p':'unir','g':'','num':a[1],'n':a[2],'i':'d:5:1'}); r=json.loads(c.recibir()); print(r,flush=True)
    if r['r']=='mira':
        c.mandar({'si':len(a)<4}); r=json.loads(c.recibir()); print(r,flush=True)
        if r.get('si') and 'sinfin' not in a: c.mandar({'fin':True}); time.sleep(1); e['grupo']=r['g']; json.dump(e,open(F,'w'))
elif q in('cuenta-datos','cuenta-ajena'):
    ya=int(time.time()*1000); c=llamar(); c.mandar({'c':'cuenta','p':'datos','g':e['grupo'] if q=='cuenta-datos' else '0'*8+'-0000-4000-8000-'+'0'*12,'h':'x'}); r=json.loads(c.recibir())
    if r['r']=='datos':
        d=r['d']; b=d['b']; print('tele tiene:',d['n'],'| vistos',[v['t'][:30] for v in b['vistos'] if not v['x']],'| canales',[x['n'] for x in b['canales'] if not x['x']],'| listas',{l['n']:len([v for v in l['i'] if not v['x']]) for l in b['listas'] if not l['x']},'| clave',bool(d['k']))
        if len(a)>1:
            b['listas'].append({'id':'local:cel','n':'Desde el celular','c':ya,'x':False,'i':[{'id':'M7lc1UVf-VE','t':'Video del celular','a':'Prueba','d':60000,'m':0,'c':ya,'x':False}]})
            b['vistos'].insert(0,{'id':'9bZkp7q19f0','t':'PSY - GANGNAM STYLE','a':'officialpsy','d':252000,'m':90000,'c':ya,'x':False}); d['i']='d:9:6'; d['n']='Nacho de prueba'; d['c']=ya
        c.mandar(d); print(json.loads(c.recibir()))
    else: print(r)
else:
    o={'c':'abrir','pedido':secrets.token_hex(8),'id':a[1],'ms':int(a[2]) if len(a)>2 else 0,'short':'short' in a,'sonando':True,'cola':[]} if q=='abrir' else {'c':'hola'} if q=='estado' else json.loads(a[1])
    t=time.time(); c=llamar(); c.mandar(o); u=''
    try:
        while time.time()-t<(3 if q=='estado' else 11):
            j=corto(json.loads(c.recibir())); 
            if j!=u: print(f'{time.time()-t:.1f}s',j); u=j
    except Exception as x: print(f'{time.time()-t:.1f}s cortó: {type(x).__name__}')
