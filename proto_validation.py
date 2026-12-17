"""Protótipo em Python da lógica de contagem do FIT ALARM.

Usado para validar limiares e a máquina de estados com movimentos sintéticos (ruído, tempos rápidos,
trapaças). A versão de produção está em app/src/main/java/com/fitalarm/app/pose/Trackers.kt
e os mesmos cenários estão em app/src/test/.../TrackerTest.kt.

Uso: python3 tools/proto_validation.py
"""
import math, random

NOSE=0; LS,RS,LE,RE,LW,RW,LH,RH,LK,RK,LA,RA = 11,12,13,14,15,16,23,24,25,26,27,28
LEFT=dict(s=LS,e=LE,w=LW,h=LH,k=LK,a=LA); RIGHT=dict(s=RS,e=RE,w=RW,h=RH,k=RK,a=RA)

class Frame:
    def __init__(s, ts, pts, noise=0.0, vis=0.95, aspect=1.333):
        s.ts=ts; s.aspect=aspect
        s.px=[0.0]*33; s.py=[0.0]*33; s.vis=[0.0]*33
        for i,(x,y) in pts.items():
            s.px[i]=x+random.gauss(0,noise); s.py[i]=y+random.gauss(0,noise); s.vis[i]=vis
    def visible(s,i,mn=0.5):
        nx=s.px[i]/s.aspect; ny=s.py[i]
        return s.vis[i]>=mn and -0.02<=nx<=1.02 and -0.02<=ny<=1.02

def smooth(prev, f, a=0.5):
    if prev is None: return f
    for i in range(33):
        f.px[i]=a*f.px[i]+(1-a)*prev.px[i]; f.py[i]=a*f.py[i]+(1-a)*prev.py[i]
    return f

def ang(f,a,b,c):
    v1=(f.px[a]-f.px[b], f.py[a]-f.py[b]); v2=(f.px[c]-f.px[b], f.py[c]-f.py[b])
    n=math.hypot(*v1)*math.hypot(*v2)
    if n<1e-6: return 180.0
    return math.degrees(math.acos(max(-1,min(1,(v1[0]*v2[0]+v1[1]*v2[1])/n))))

def tilt_h(f,a,b):  # inclinação do segmento a->b em relação à horizontal (0..90)
    dx=abs(f.px[b]-f.px[a]); dy=abs(f.py[b]-f.py[a])
    return math.degrees(math.atan2(dy,dx))

def pick(f,keys):
    sl=sum(f.vis[LEFT[k]] for k in keys); sr=sum(f.vis[RIGHT[k]] for k in keys)
    return LEFT if sl>=sr else RIGHT

class Gate:
    """Acumulador com decaimento: tolera frames ruins isolados."""
    def __init__(s): s.acc=0.0; s.last=None
    def feed(s,ok,ts,hold):
        dt=0 if s.last is None else min(ts-s.last,200); s.last=ts
        s.acc = s.acc+dt if ok else max(0.0, s.acc-2*dt)
        return s.acc>=hold
    def reset(s): s.acc=0.0; s.last=None

class Base:
    def __init__(s): s.reps=0; s.hold=0; s.active=False; s.gate=Gate(); s.lost=-1; s.last=None; s.fb=''
    def deact(s): s.active=False; s.gate.reset()

class PushUp(Base):
    state='UP'; _last=None; depthMs=0
    def update(s,f):
        ts=f.ts; keys=['s','e','w','h','k','a']; sd=pick(f,keys)
        if not all(f.visible(sd[k]) for k in keys): s.fb='FULLBODY'; s.gate.reset(); return
        dt=0 if s._last is None else min(ts-s._last,200); s._last=ts
        S,E,W,H,A=sd['s'],sd['e'],sd['w'],sd['h'],sd['a']
        tilt=tilt_h(f,S,H); body=ang(f,S,H,A); elbow=ang(f,S,E,W); horiz=tilt<=40
        if not s.active:
            ok=horiz and elbow>=150 and body>=145
            s.fb='POS' if not horiz else ('STRAIGHT' if body<145 else 'EXTEND')
            if s.gate.feed(ok,ts,700): s.active=True; s.state='UP'; s.lost=-1; s.fb='READY'
            return
        if not horiz:
            if s.lost<0: s.lost=ts
            if ts-s.lost>1500: s.deact()
            s.fb='POS'; return
        s.lost=-1; s.fb=''
        if s.state=='UP':
            if elbow<130: s.state='DOWN'; s.minE=elbow; s.broken=False; s.t0=ts; s.depthMs=0
        else:
            s.minE=min(s.minE,elbow)
            if elbow<=100: s.depthMs+=dt
            if body<140: s.broken=True
            if elbow>=150:
                if s.minE<=100 and s.depthMs>=200 and not s.broken and ts-s.t0>=500: s.reps+=1; s.fb='REP'
                elif s.broken: s.fb='STRAIGHT'
                else: s.fb='LOWER'
                s.state='UP'

class Squat(Base):
    state='UP'; _last=None; depthMs=0
    def update(s,f):
        ts=f.ts; knees=[]
        dt=0 if s._last is None else min(ts-s._last,200); s._last=ts
        for sd in (LEFT,RIGHT):
            if all(f.visible(sd[k]) for k in ('h','k','a')): knees.append(ang(f,sd['h'],sd['k'],sd['a']))
        sh=[sd for sd in (LEFT,RIGHT) if f.visible(sd['s']) and f.visible(sd['h'])]
        if not knees or not sh: s.fb='FULLBODY'; s.gate.reset(); return
        kmax,kmin=max(knees),min(knees)
        hx=sum(f.px[sd['h']] for sd in sh)/len(sh); hy=sum(f.py[sd['h']] for sd in sh)/len(sh)
        sx=sum(f.px[sd['s']] for sd in sh)/len(sh); sy=sum(f.py[sd['s']] for sd in sh)/len(sh)
        tors=math.degrees(math.atan2(abs(sx-hx), hy-sy)); upright=tors<=70
        if not s.active:
            s.fb='STAND'
            if s.gate.feed(upright and kmin>=155,ts,700): s.active=True; s.state='UP'; s.fb='READY'
            return
        s.fb=''
        if not upright: 
            s.torsoBad=True; s.fb='TORSO'
        if s.state=='UP':
            s.torsoBad=False
            if kmax<140 and upright: s.state='DOWN'; s.minK=kmax; s.t0=ts; s.torsoBad=False; s.depthMs=0
        else:
            s.minK=min(s.minK,kmax)
            if kmax<=112: s.depthMs+=dt
            if kmin>=155:
                if s.minK<=112 and s.depthMs>=200 and not s.torsoBad and ts-s.t0>=600: s.reps+=1; s.fb='REP'
                elif s.torsoBad: s.fb='TORSO'
                else: s.fb='LOWER'
                s.state='UP'

class Jack(Base):
    state='CLOSED'
    def update(s,f):
        ts=f.ts; need=[NOSE,LS,RS,LW,RW,LH,RH,LA,RA]
        if not all(f.visible(i) for i in need): s.fb='FULLBODY'; s.gate.reset(); return
        mx=(f.px[LS]+f.px[RS])/2; my=(f.py[LS]+f.py[RS])/2; hx=(f.px[LH]+f.px[RH])/2; hy=(f.py[LH]+f.py[RH])/2
        torso=math.hypot(mx-hx,my-hy); sw=abs(f.px[LS]-f.px[RS])
        if torso<1e-4 or sw<0.5*torso: s.fb='FACE'; s.gate.reset(); return
        armL=(f.py[LS]-f.py[LW])/torso; armR=(f.py[RS]-f.py[RW])/torso
        feet=abs(f.px[LA]-f.px[RA])/sw
        closed=max(armL,armR)<-0.35 and feet<1.15
        opened=f.py[LW]<f.py[NOSE] and f.py[RW]<f.py[NOSE] and feet>=1.5
        if not s.active:
            s.fb='STAND'
            if s.gate.feed(closed,ts,500): s.active=True; s.state='CLOSED'; s.fb='READY'
            return
        s.fb=''
        if s.state=='CLOSED':
            if opened: s.state='OPEN'; s.t0=ts
        else:
            if closed:
                if ts-s.t0>=250: s.reps+=1; s.fb='REP'
                s.state='CLOSED'

class SitUp(Base):
    state='LYING'; _last=None; topMs=0
    def update(s,f):
        ts=f.ts; keys=['s','h','k']; sd=pick(f,keys)
        if not all(f.visible(sd[k]) for k in keys): s.fb='FULLBODY'; s.gate.reset(); return
        dt=0 if s._last is None else min(ts-s._last,200); s._last=ts
        S,H=sd['s'],sd['h']; incl=tilt_h(f,H,S); above=f.py[S]<f.py[H]
        if not s.active:
            s.fb='LIE'
            if s.gate.feed(incl<=25,ts,700): s.active=True; s.state='LYING'; s.fb='READY'
            return
        s.fb=''
        if s.state=='LYING':
            if incl>35: s.state='RISING'; s.maxI=incl; s.t0=ts; s.top=False; s.topMs=0
        else:
            s.maxI=max(s.maxI,incl)
            if incl>=60 and above: s.topMs+=dt
            if s.topMs>=150: s.top=True
            if incl<=28:
                if s.top and ts-s.t0>=600: s.reps+=1; s.fb='REP'
                else: s.fb='HIGHER'
                s.state='LYING'

class Plank(Base):
    def update(s,f):
        ts=f.ts; keys=['s','h','k','a']; sd=pick(f,keys)
        if not all(f.visible(sd[k]) for k in keys): s.fb='FULLBODY'; s.gate.reset(); s.last=None; return
        S,H,A=sd['s'],sd['h'],sd['a']
        valid=tilt_h(f,S,H)<=35 and ang(f,S,H,A)>=150
        dt=0 if s.last is None else min(ts-s.last,400); s.last=ts
        if not s.active:
            if s.gate.feed(valid,ts,800): s.active=True
            return
        if valid: s.hold+=dt; s.lost=-1; s.fb=''
        else:
            s.fb='FORM'
            if s.lost<0: s.lost=ts
            if ts-s.lost>3000: s.deact()

# -------- geradores sintéticos (unidade = altura da imagem; y para baixo) --------
H_=0.9
def push_pts(h, sag=0.0, standing=False):
    u,fo=0.167,0.13; torso,thigh,shank=0.26,0.22,0.22; Ltot=torso+thigh+shank
    gy=0.86; A=(1.15,gy-0.03)
    d=max(0.17,min(0.296,h))
    sx=A[0]-math.sqrt(max(Ltot**2-(h-0.03)**2,1e-6)); sy=gy-h
    S=(sx,sy); W=(sx,gy)
    # cotovelo para trás (em direção aos pés)
    cosa=(u*u+fo*fo-d*d)/(2*u*fo); al=math.acos(max(-1,min(1,cosa)))
    # interseção de círculos S(u) W(fo)
    dx,dy=W[0]-S[0],W[1]-S[1]; dd=math.hypot(dx,dy); a_=(u*u-fo*fo+dd*dd)/(2*dd); hh=math.sqrt(max(u*u-a_*a_,0))
    mx,my=S[0]+a_*dx/dd,S[1]+a_*dy/dd
    E=(mx+hh*dy/dd, my-hh*dx/dd)
    if E[0]<S[0]: E=(mx-hh*dy/dd, my+hh*dx/dd)
    t=torso/Ltot; Hp=(S[0]+(A[0]-S[0])*t, S[1]+(A[1]-S[1])*t+sag)
    K=(Hp[0]+(A[0]-Hp[0])*0.5, Hp[1]+(A[1]-Hp[1])*0.5)
    pts={LS:S,RS:(S[0]+0.01,S[1]),LE:E,RE:(E[0]+.01,E[1]),LW:W,RW:(W[0]+.01,W[1]),LH:Hp,RH:(Hp[0]+.01,Hp[1]),LK:K,RK:K,LA:A,RA:A,NOSE:(S[0]-0.1,S[1]-0.03)}
    return pts

def squat_pts(k):
    A=(0.7,0.9); sh,th,to=0.22,0.22,0.26
    beta=math.radians(min(40,0.4*(180-k)))
    K=(A[0]-sh*math.sin(beta), A[1]-sh*math.cos(beta))
    th2=math.radians(90)-beta-math.radians(k)
    Hp=(K[0]+th*math.cos(th2), K[1]+th*math.sin(th2))
    gam=math.radians(min(60,0.5*(180-k)))
    S=(Hp[0]-to*math.sin(gam), Hp[1]-to*math.cos(gam))
    return {LS:S,RS:S,LH:Hp,RH:Hp,LK:K,RK:K,LA:A,RA:A,NOSE:(S[0]-0.05,S[1]-0.12),LE:S,RE:S,LW:S,RW:S}

def jack_pts(armA, legB, cx=0.67):
    sy,hy=0.32,0.56; sw=0.117; hw=0.08; arm=0.30; leg=0.38
    P={NOSE:(cx,0.2)}
    for sgn,(S,E,W,H,K,A) in ((-1,(LS,LE,LW,LH,LK,LA)),(1,(RS,RE,RW,RH,RK,RA))):
        sx=cx+sgn*sw; P[S]=(sx,sy)
        a=math.radians(armA); w=(sx+sgn*arm*math.sin(a), sy+arm*math.cos(a)); P[W]=w; P[E]=((sx+w[0])/2,(sy+w[1])/2)
        hx=cx+sgn*hw; P[H]=(hx,hy); b=math.radians(legB); an=(hx+sgn*leg*math.sin(b), hy+leg*math.cos(b)); P[A]=an; P[K]=((hx+an[0])/2,(hy+an[1])/2)
    return P

def situp_pts(tau):
    Hp=(0.8,0.80); t=math.radians(tau); to=0.26
    S=(Hp[0]-to*math.cos(t), Hp[1]-to*math.sin(t))
    K=(Hp[0]+0.22*math.cos(math.radians(50)), Hp[1]-0.22*math.sin(math.radians(50))); A=(K[0]+0.12,0.82)
    return {LS:S,RS:S,LH:Hp,RH:Hp,LK:K,RK:K,LA:A,RA:A,NOSE:(S[0]-0.1,S[1]-0.05),LE:S,RE:S,LW:S,RW:S}

def plank_pts(sag=0.0):
    p=push_pts(0.17, sag); return p

def run(tr, gen, T, rep_s, n, fps=20, noise=0.006, warm_s=1.5, seed=1, drop=0.0):
    random.seed(seed); prev=None; ts=0
    total=int((warm_s+rep_s*n+1)*fps)
    for i in range(total):
        ts=int(i*1000/fps); t=i/fps
        ph=max(0,t-warm_s)/rep_s
        phase = 0.0 if t<warm_s or ph>=n else (1-math.cos(2*math.pi*(ph%1)))/2
        if random.random()<drop: continue
        f=Frame(ts, gen(phase), noise=noise); f=smooth(prev,f); prev=f
        tr.update(f)
    return tr

if __name__=='__main__':
    for noise in (0.0,0.006,0.012):
        r={}
        r['pushup']=run(PushUp(),lambda p: push_pts(0.296-0.12*p),0,2.0,10,noise=noise).reps
        r['squat']=run(Squat(),lambda p: squat_pts(172-85*p),0,2.5,10,noise=noise).reps
        r['jack']=run(Jack(),lambda p: jack_pts(5+165*p, 3+24*p),0,1.0,10,noise=noise).reps
        r['situp']=run(SitUp(),lambda p: situp_pts(6+74*p),0,2.5,10,noise=noise).reps
        pl=run(Plank(),lambda p: plank_pts(0),0,1,20,noise=noise); r['plank_s']=pl.hold/1000
        print('noise',noise,r)
    print('--- trapaças / forma incorreta (esperado 0) ---')
    # flexão rasa (cotovelo ~130)
    print('pushup raso', run(PushUp(),lambda p: push_pts(0.296-0.045*p),0,2.0,10).reps)
    # braços balançando em pé p/ tracker de flexão (corpo vertical)
    def standing_waving(p):
        P=jack_pts(5+165*p,3); return P
    print('pushup em pe c/ bracos', run(PushUp(),standing_waving,0,1.0,10).reps)
    # agachamento: só flexionar joelhos deitado (tronco horizontal)
    def lying_knees(p):
        k=172-85*p; P=squat_pts(172)
        Hp=(0.8,0.80); S=(0.54,0.80); K=(Hp[0]+0.22*math.cos(math.radians(180-k)), Hp[1]-0.22*math.sin(math.radians(180-k)))
        return {LS:S,RS:S,LH:Hp,RH:Hp,LK:K,RK:K,LA:(K[0]+0.1,0.82),RA:(K[0]+0.1,0.82),NOSE:(0.45,0.8),LE:S,RE:S,LW:S,RW:S}
    print('squat deitado', run(Squat(),lying_knees,0,2.0,10).reps)
    print('jack so bracos', run(Jack(),lambda p: jack_pts(5+165*p,3),0,1.0,10).reps)
    print('jack so pernas', run(Jack(),lambda p: jack_pts(5,3+24*p),0,1.0,10).reps)
    print('situp raso (35 graus)', run(SitUp(),lambda p: situp_pts(6+29*p),0,2.5,10).reps)
    print('squat raso (k=130)', run(Squat(),lambda p: squat_pts(172-42*p),0,2.5,10).reps)
    print('pushup quadril caido', run(PushUp(),lambda p: push_pts(0.296-0.12*p, sag=0.10),0,2.0,10).reps)
    print('plank quadril caido hold', run(Plank(),lambda p: plank_pts(0.12),0,1,20).hold/1000)
    print('pushup com 15% de frames perdidos', run(PushUp(),lambda p: push_pts(0.296-0.12*p),0,2.0,10,drop=0.15).reps)
    print('jack rapido 0.6s', run(Jack(),lambda p: jack_pts(5+165*p, 3+24*p),0,0.6,10,fps=25).reps)
