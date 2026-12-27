import gzip,json
D='data_16635/'
L=json.load(gzip.open(D+'card_logic.json.gz')); N={k:v.get('effective_record',{}) for k,v in L['nodes'].items()}
skip=('Effect','Export','FileName','SWF','Scale','Shadow','HealthBar','Sound','TID','Prestige','Anim','Outline','StatsTags','Clip','Filter','ShaderFX','ProjectileStart','Icon','Asset','Rarity','Audio','Skew','Visual')
def clean(o):
    if isinstance(o,dict): return {k:clean(v) for k,v in o.items() if not any(s in k for s in skip) and k!='Name'}
    if isinstance(o,list): return [clean(x) for x in o]
    return o
def find(n): return {k:clean(v) for k,v in N.items() if k.split('.',1)[1]==n}
