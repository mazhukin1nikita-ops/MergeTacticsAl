import sys; sys.path.insert(0,'/home/claude/w/fly'); from data import *; import torch; from train import Net
m=Net(); m.load_state_dict(torch.load(sys.argv[1])); m.eval(); z=np.load('/home/claude/w/fly/views.npz'); V=z['V']; R=z['R']; F=z['F']; L=[]; seen={('b21',f) for f in B21}|{('rec4',f) for f in R4}|{('b21',111)}
with torch.no_grad():
    for i in range(0,len(V),64):
        h=m(torch.from_numpy(V[i:i+64].astype(np.float32)/255).permute(0,3,1,2)).sigmoid().numpy()[:,0]
        for j in range(len(h)):
            if (str(R[i+j]),int(F[i+j])) in seen: continue
            q=h[j].copy()
            for _ in range(3):
                y,x=divmod(int(q.argmax()),q.shape[1])
                if q[y,x]<.2: break
                L.append((i+j,x*8+4,y*8+4)); q[max(0,y-3):y+4,max(0,x-3):x+4]=0
np.save('hard.npy',np.array(L)); print(len(L))
