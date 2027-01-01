"""toca.py ver | hay TEXTO | toca TEXTO | codigo : lee la pantalla de la tele virtual."""
import sys,re,subprocess
def sh(*a): return subprocess.run(['adb','shell',*a],capture_output=True,text=True,timeout=40,stdin=subprocess.DEVNULL).stdout
sh('uiautomator dump /sdcard/u.xml'); s=sh('cat /sdcard/u.xml'); L=[]
for m in re.finditer(r'<node[^>]*>',s):
    x=m[0]; g=lambda k:(re.search(k+'="([^"]*)"',x) or [0,''])[1]; n=g('text') or g('content-desc')
    if n: L.append((n,list(map(int,re.findall(r'\d+',g('bounds')))),g('focused')))
q=sys.argv[1]; t=sys.argv[2].lower() if len(sys.argv)>2 else ''
if q=='ver': print('\n'.join(f'{b} {"*" if f=="true" else " "} {n[:90]}' for n,b,f in L))
elif q=='codigo': print(next((re.sub(r'\D','',n) for n,b,f in L if re.fullmatch(r'\d{3} \d{3}|(\d ){5}\d|\d{6}',n)),''))
else:
    c=sorted([(n.lower()!=t,b,n) for n,b,f in L if t in n.lower()],key=lambda z:z[0])
    if not c: print('no está:',t); sys.exit(1)
    # «ultimo»: un título y su botón dicen lo mismo; el botón va después.
    if q=='ultimo': c=[z for z in c if z[0]==c[0][0]][-1:]
    if q in('toca','ultimo'): a=c[0][1]; sh('input','tap',str((a[0]+a[2])//2),str((a[1]+a[3])//2)); print('toqué',c[0][2][:60])
