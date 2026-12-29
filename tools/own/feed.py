import pyarrow.parquet as pq,json,re,sys
B=lambda k: re.sub(r'-(ev\d|hero)$','',k)
M=json.load(open('/home/claude/w/relog/names.json')); ali={'hog_rider':'hog','the_log':'log','barbarian_barrel':'barb_barrel','giant_snowball':'snowball','elixir_collector':'collector','x_bow':'xbow'}
def nm(k): k=B(k).replace('-','_'); return M.get(ali.get(k,k))
TW={'tower-princess':'King_PrincessTowers','royal-chef':'King_ChefTowers','dagger-duchess':'King_KnifeTowers','cannoneer':'King_CannonTowers'}
H26=frozenset('hog-rider musketeer ice-golem ice-spirit skeletons cannon fireball the-log'.split()); LG={'Ultimate Champion':3,'Grand Champion':2,'Royal Champion':1}
sh=int(sys.argv[1]); only=len(sys.argv)>2 and sys.argv[2]; lim=int(sys.argv[3]) if len(sys.argv)>3 else 10**9; k=0; w=sys.stdout.write; done=0
for bt in pq.ParquetFile('/home/claude/w/logs/d/replays/part-%06d.parquet'%sh).iter_batches(300,columns=['payload_json','ranked_league']):
    for js,lg in zip(bt['payload_json'].to_pylist(),bt['ranked_league'].to_pylist()):
        i=sh*5000+k; k+=1
        if done>=lim: break
        P=json.loads(js); S=[P['battle'][q]['players'][0] for q in ('team','opponent')]; dk=[p['deck'] for p in S]
        if any(len(d)!=8 for d in dk): continue
        base=[frozenset(B(c['card_key']) for c in d) for d in dk]; h26=H26 in base; hog=any('hog-rider' in b for b in base)
        if only=='26' and not h26: continue
        if any(nm(c['card_key']) is None for d in dk for c in d) or any(p['tower_card']['card_key'] not in TW for p in S): continue
        first=[{},{}];cnt=[0,0];ev=[]; bad=False
        for e in P['events']:
            s=0 if e['side']=='team' else 1; t=round(e['time_seconds']*20)
            if e['kind']!='play_card': ev.append('%d\t%d\t-\t0\t0\n'%(t,s)); continue
            c=e['card_key']; xy=e['coordinates']['native_world_units']
            if xy is None: bad=True; break
            first[s].setdefault(B(c),cnt[s]); cnt[s]+=1; ev.append('%d\t%d\t%s\t%d\t%d\n'%(t,s,nm(c),xy['x'],xy['y']))
        if bad: continue
        f=[p.get('source_final_tower_hp') or {} for p in S]; g=lambda i,q: f[i].get(q) or 0
        full=h26 or hog
        w('B %d %d %d %d %d %d %d %d %d %d %d %d %s %d %s %d\n'%(i,P['battle']['team']['crowns'],P['battle']['opponent']['crowns'],g(0,'king'),g(0,'princess0'),g(0,'princess1'),g(1,'king'),g(1,'princess0'),g(1,'princess1'),LG.get(lg,0),1000,40,TW[S[0]['tower_card']['card_key']],S[0]['tower_card']['level'],TW[S[1]['tower_card']['card_key']],S[1]['tower_card']['level']))
        for s in (0,1):
            for c in sorted(dk[s],key=lambda c:first[s].get(B(c['card_key']),99)):
                q=c['card_key']; w('%s\t%d\t%d\n'%(nm(q),1 if re.search(r'-ev\d$',q) else 2 if q.endswith('-hero') else 0,c['level']))
        w('%d\n'%len(ev)); w(''.join(ev)); done+=1
