"""ui.py <port> step... ; steps: tap=TEXT  type=TEXT  key=NAME  wait=SEC  shot=FILE  show  swipe  expect=TEXT"""
import subprocess,sys,re,html,time,os
A=os.environ['LOCALAPPDATA']+r'\Android\Sdk\platform-tools\adb.exe'; D='emulator-'+sys.argv[1]
sys.stdout.reconfigure(encoding='utf8')
def adb(*a,t=20): 
    try: return subprocess.run([A,'-s',D,*a],capture_output=True,timeout=t).stdout
    except subprocess.TimeoutExpired: return b''
def nodes():
    for _ in range(3):
        s=adb('exec-out','uiautomator','dump','/dev/tty').decode('utf8','replace'); r=[]
        for n in re.findall(r'<node [^>]*>',s):
            g=lambda k:html.unescape((re.search(' '+k+'="([^"]*)"',n) or [0,''])[1])
            b=list(map(int,re.findall(r'\d+',g('bounds')))); r.append((g('text') or g('content-desc'),(b[0]+b[2])//2,(b[1]+b[3])//2,g('class').split('.')[-1],g('checked'),g('selected')))
        if any(x[0] for x in r): return r
        time.sleep(1.5)
    return []
def find(t):
    for _ in range(4):
        r=nodes(); m=[x for x in r if x[0]==t] or [x for x in r if t.lower() in x[0].lower()]
        if m: return m[-1]
        time.sleep(1.5)
for s in sys.argv[2:]:
    k,_,v=s.partition('=')
    if k=='tap':
        m=find(v)
        if not m: print('NOT FOUND',v,'| on screen:',[x[0] for x in nodes() if x[0]]); sys.exit(1)
        adb('shell','input','tap',str(m[1]),str(m[2])); print('tapped',v); time.sleep(1.5)
    elif k=='field':
        f=[x for x in nodes() if x[3]=='EditText'][int(v)]; adb('shell','input','tap',str(f[1]),str(f[2])); time.sleep(1)
    elif k=='type': adb('shell','input','text',v.replace(' ','%s')); time.sleep(1)
    elif k=='key': adb('shell','input','keyevent',v); time.sleep(1)
    elif k=='wait': time.sleep(float(v))
    elif k=='swipe': adb('shell','input','swipe','240','640','240','200','300'); time.sleep(1)
    elif k=='shot': open(v,'wb').write(adb('exec-out','screencap','-p'))
    elif k=='expect': print('ok  ' if find(v) else 'MISSING',v)
    elif k=='show': print([x[0] for x in nodes() if x[0]])
