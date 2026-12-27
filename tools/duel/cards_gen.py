import sys; sys.path.insert(0,'tools/duel')
from nodes_lib import *
import json
K=2.56 # множитель карт 11-го уровня (rarity_curves.Common)
def node(n):
    for ns in ('CHARACTER','BUILDING','EXT'):
        if ns+'.'+n in N: return N[ns+'.'+n]
    raise KeyError(n)
def proj(n):
    for ns in ('PROJECTILE','EXT'):
        if ns+'.'+n in N: return N[ns+'.'+n]
    return None
def lv(x): return int(x*K+1e-6)
def unit(n,**ov):
    c=node(n); u={}
    u['hp']=lv(c.get('Hitpoints',1)); 
    if c.get('ShieldHitpoints'): u['sh']=lv(c['ShieldHitpoints'])
    p=proj(c['Projectile']) if c.get('Projectile') else None
    if n=='Princess': p=proj('PrincessProjectile')
    d=c.get('Damage') if not p else p.get('Damage')
    u['dmg']=lv(d or 0)
    u['hit']=c.get('HitSpeed',1000); u['load']=c.get('LoadTime',0); u['rng']=c.get('Range',500); u['sight']=c.get('SightRange',5500); u['spd']=c.get('Speed',0); u['rad']=c.get('CollisionRadius',500); u['mass']=c.get('Mass',5); u['depl']=c.get('DeployTime',1000)
    if c.get('FlyingHeight'): u['fly']=1
    if c.get('AttacksAir'): u['air']=1
    if c.get('TargetOnlyBuildings'): u['bld']=1
    if c.get('IsBuilding'): u['isb']=1; u['spd']=0
    if c.get('JumpEnabled') or c.get('Hovering'): u['jump']=1
    if c.get('Kamikaze'): u['kam']=1
    if c.get('IgnorePushback'): u['nopush']=1
    a=c.get('AreaDamageRadius') if not p else p.get('Radius')
    if a and not (p and p.get('ProjectileRange',0)>10): u['aoe']=a
    if p and p.get('AoeToAir') is None and u.get('aoe'): u['aoeg']=1
    if c.get('SelfAsAoeCenter'): u['self']=1
    if p: u['psp']=p.get('Speed',1000)
    if c.get('ChargeSpeedMultiplier'): u['dsp']=lv(c['DamageSpecial']); u['chg']=c['ChargeRange']*10
    if c.get('LifeTime'): u['life']=c['LifeTime']
    if c.get('MinimumRange'): u['minr']=c['MinimumRange']
    if c.get('VariableDamage2'): u['v2']=lv(c['VariableDamage2']); u['v3']=lv(c['VariableDamage3'])
    if c.get('CrownTowerDamagePercent'): u['ct']=100+c['CrownTowerDamagePercent']
    if p and p.get('ProjectileRange',0)>10: u['line']=p['ProjectileRange']; u['lw']=p['ProjectileRadius']; 
    if p and p.get('Pushback'): u['push']=p['Pushback']
    if p and p.get('ChainedHitCount'): u['chain']=p['ChainedHitCount']; u['chr']=p['ChainedHitRadius']
    b=(p or {}).get('TargetBuff') or c.get('BuffOnDamage'); bt=(p or {}).get('BuffTime') or c.get('BuffOnDamageTime')
    if b in('ZapFreeze','Freeze'): u['stun']=bt
    if b=='IceWizardSlowDown': u['slow']=bt
    if c.get('MultipleTargets'): u['multi']=c['MultipleTargets']
    if c.get('SpawnCharacter') and c.get('SpawnPauseTime') and not c.get('SpawnAttach'): u['sp']=c['SpawnCharacter']; u['spn']=c.get('SpawnNumber',1); u['spt']=c['SpawnPauseTime']; u['sps']=c.get('SpawnStartTime',1000)
    if c.get('DeathSpawnCharacter') and 'Bomb' not in c['DeathSpawnCharacter'] and 'Container' not in c['DeathSpawnCharacter']: u['ds']=c['DeathSpawnCharacter']; u['dsn']=c.get('DeathSpawnCount',1); u['dsr']=c.get('DeathSpawnRadius',500)
    if c.get('DashDamage') and c.get('DashMaxRange'): u['dash']=lv(c['DashDamage']); u['dmin']=c['DashMinRange']; u['dmax']=c['DashMaxRange']; u['dcd']=c['DashCooldown']; u['dspd']=c['JumpSpeed']*4
    if c.get('DashRadius'): u['drad']=c['DashRadius']
    if c.get('AttackPushBack'): u['recoil']=c['AttackPushBack']
    if c.get('HidesWhenNotAttacking'): u['hide']=1
    if c.get('ManaOnDeathForOpponent'): u['gift']=c['ManaOnDeathForOpponent']
    u.update(ov); return {k:v for k,v in u.items() if v not in(0,None,'')}
U={}
def add(n,**ov): U[n]=unit(n,**ov); return n
C=[]
def card(i,ru,ic,raw,troops,**kw):
    s='SPELL_CHARACTER.'+raw; c=None
    for k in N:
        if k.startswith('SPELL') and k.split('.',1)[1]==raw and 'ManaCost' in N[k] and not k.startswith(('SPELL_EVOLVED','SPELL_HERO')): c=N[k]; break
    C.append(dict(id=i,ru=ru,ic=ic,cost=c['ManaCost'],kind=kw.pop('kind','troop'),troops=troops,**kw))
def T(i,ru,ic,raw,n=1,r=700,u=None,**ov):
    u=u or N_sum(raw); add(u,**ov); card(i,ru,ic,raw,[(u,n,r)])
def N_sum(raw):
    for k in N:
        if k.startswith('SPELL') and k.split('.',1)[1]==raw and 'SummonCharacter' in N[k] and not k.startswith(('SPELL_EVOLVED','SPELL_HERO')): return N[k]['SummonCharacter']
T('knight','Рыцарь','🗡️','Knight'); T('archers','Лучницы','🏹','Archer',2,600); T('goblins','Гоблины','👺','Goblins',4); T('giant','Гигант','🧔','Giant'); T('pekka','П.Е.К.К.А.','🤖','Pekka')
T('minions','Миньоны','👿','Minions',3,700); T('balloon','Воздушный шар','🎈','Balloon',dd=lv(94),ddr=3000,ddt=3000,psp=0,dmg=lv(250)); add('Skeleton'); T('witch','Ведьма','🧙‍♀️','Witch'); T('barbarians','Варвары','👱','Barbarians',5)
add('Golemite',dd=lv(39),ddr=2000,dpush=900); T('golem','Голем','🗿','Golem',dd=lv(88),ddr=2000,dpush=1800); T('skeletons','Скелеты','💀','Skeletons',3); T('valkyrie','Валькирия','🪓','Valkyrie'); T('skeleton_army','Армия скелетов','☠️','SkeletonArmy',15,1700)
T('bomber','Подрывник','🧨','Bomber'); T('musketeer','Мушкетёр','🔫','Musketeer'); T('baby_dragon','Дракончик','🐲','BabyDragon'); T('prince','Принц','🏇','Prince'); T('wizard','Колдун','🧙','Wizard'); T('mini_pekka','Мини П.Е.К.К.А.','⚔️','MiniPekka')
T('spear_goblins','Гоблины-копейщики','🎯','SpearGoblins',3,800); T('giant_skeleton','Гигантский скелет','💣','GiantSkeleton',dd=lv(269),ddr=3000,ddt=3000,dpush=1800); T('hog','Всадник на кабане','🐗','HogRider'); T('minion_horde','Орда миньонов','😈','MinionHorde',6,1000)
add('IceWizard'); card('ice_wizard','Ледяной колдун','🧊','IceWizard',[('IceWizard',1,0)],ed=lv(33),er=3000,eslow=2500)
T('royal_giant','Королевский гигант','🏰','RoyalGiant'); T('guards','Стражи','🛡️','SkeletonWarriors',3,800); T('princess','Принцесса','👸','Princess'); T('dark_prince','Тёмный принц','🐎','DarkPrince')
card('three_musketeers','Три мушкетёра','💂','ThreeMusketeers',[('ThreeMusk',3,1200)]); U['ThreeMusk']=dict(unit('Musketeer'),hp=lv(354),dmg=lv(80),hit=1300,load=700)
add('LavaPups'); T('lava_hound','Адская гончая','🌋','LavaHound'); T('ice_spirit','Ледяной дух','❄️','IceSpirits'); T('fire_spirit','Огненный дух','🔥','FireSpirits'); T('miner','Шахтёр','⛏️','Miner'); C[-1]['any']=1
T('sparky','Спарки','⚡','ZapMachine'); T('bowler','Вышибала','🎳','Bowler'); T('lumberjack','Дровосек','🌲','RageBarbarian',drage=5500,dd=lv(70),ddr=3000); T('battle_ram','Таран','🪵','BattleRam'); add('Barbarian')
T('inferno_dragon','Пламенный дракон','🐉','InfernoDragon'); T('ice_golem','Ледяной голем','⛄','IceGolemite',dd=lv(33),ddr=2000,dslow=2000); T('mega_minion','Мегаминьон','👾','MegaMinion'); T('dart_goblin','Гоблин с дротиками','🪃','BlowdartGoblin')
add('SpearGoblin'); T('goblin_gang','Банда гоблинов','👹','GoblinGang',3,900); C[-1]['troops'].append(('SpearGoblin',3,1400))
add('ElectroWizard'); card('electro_wizard','Электроколдун','🌩️','ElectroWizard',[('ElectroWizard',1,0)],ed=lv(75),er=3000,estun=500)
T('elite_barbarians','Элитные варвары','💪','AngryBarbarians',2); T('hunter','Охотник','🧢','Hunter',line=6500,lw=300,cone=10); T('executioner','Палач','🪚','AxeMan',boom=1); T('bandit','Бандитка','🥷','Assassin'); add('Recruit'); card('royal_recruits','Королевские рекруты','🎖️','RoyalRecruits',[('Recruit',6,-7000)])
add('Bat'); T('night_witch','Ночная ведьма','🌙','DarkWitch'); T('bats','Летучие мыши','🦇','Bats',5,900); T('royal_ghost','Королевский призрак','👻','Ghost',invis=2000)
T('ram_rider','Наездница на баране','🐏','RamRider',bola=lv(41)); T('zappies','Разрядники','🔋','MiniSparkys',3,1000); add('RascalGirl'); T('rascals','Хулиганы','🧒','Rascals'); C[-1]['troops'].append(('RascalGirl',2,-1500))
T('cannon_cart','Пушка на колёсах','🛒','MovingCannon'); T('mega_knight','Мегарыцарь','🦾','MegaKnight',spd=60); C[-1].update(ed=lv(168),er=2200,epush=1000); T('skeleton_barrel','Бочка со скелетами','🛢️','SkeletonBalloon',ds='Skeleton',dsn=7,dsr=1480,dd=lv(64),ddr=2000,dpush=1000,kam=1)
T('flying_machine','Летучая машина','🚁','DartBarrell'); T('wall_breakers','Стенобои','💥','Wallbreakers',2,750,dmg=lv(118),aoe=1500); T('royal_hogs','Королевские кабаны','🐖','RoyalHogs',4,-1750)
T('goblin_giant','Гоблин-гигант','🎒','GoblinGiant',ds='SpearGoblin',dsn=2,dsr=500,rider=lv(32)); T('fisherman','Рыбак','🎣','Fisherman',hook=7000); T('magic_archer','Маг-лучник','✨','EliteArcher'); T('electro_dragon','Электродракон','🐍','ElectroDragon')
T('firecracker','Огненная лучница','🎆','Firecracker',dmg=lv(25),shrap=5000,aoe=0); add('ElixirGolem4'); add('ElixirGolem2'); T('elixir_golem','Эликсирный голем','🧪','ElixirGolem'); T('skeleton_dragons','Скелеты-драконы','🦴','SkeletonDragons',2,1500)
T('electro_spirit','Электрический дух','💡','ElectroSpirit'); T('electro_giant','Электрогигант','🗼','ElectroGiant',refl=lv(75)); T('goblin_demolisher','Гоблин-подрывник','🧰','GoblinDemolisher',dd=lv(158),ddr=2500,dpush=2000); T('berserker','Берсерк','😡','Berserker',dmg=lv(40))
B=dict(kind='building')
def Bd(i,ru,ic,raw,u=None,**ov): u=u or N_sum(raw); add(u,**ov); card(i,ru,ic,raw,[(u,1,0)],kind='building')
Bd('cannon','Пушка','💣','Cannon'); C[-1]['ic']='🔘'; Bd('goblin_hut','Хижина гоблинов','🛖','GoblinHut',sp='SpearGoblin',spn=1,spt=2200,sps=1000,near=6000,dmg=0); Bd('mortar','Мортира','🎇','Mortar'); Bd('inferno_tower','Адская башня','🔥','InfernoTower'); C[-1]['ic']='♨️'
Bd('bomb_tower','Башня-бомбежка','🧱','BombTower',dd=lv(87),ddr=3000,ddt=3000); Bd('barbarian_hut','Хижина варваров','🏚️','BarbarianHut',dmg=0); Bd('tesla','Тесла','🔌','Tesla'); Bd('collector','Сборщик эликсира','💧','Elixir Collector',u='ElixirCollector',mana=15000,dmg=0)
Bd('xbow','Арбалет','🏹','Xbow'); C[-1]['ic']='🎪'; Bd('tombstone','Надгробие','🪦','Tombstone',dmg=0); add('GoblinBrawler'); Bd('goblin_cage','Клетка с гоблином','🗄️','GoblinCage',dmg=0); add('Goblin'); Bd('goblin_drill','Гоблинский бур','🔩','GoblinDrill',u='GoblinDrill',dmg=0); C[-1].update(any=1,ed=lv(33),er=2000)
T('furnace','Печь','🏮','FirespiritHut',dmg=lv(70),sp='FireSpirits',spn=1,spt=5000,sps=3050,psp=600)
def S(i,ru,ic,raw,**kw): card(i,ru,ic,raw,[],kind='spell',**kw)
S('fireball','Огненный шар','☄️','Fireball',t='hit',dmg=lv(269),r=2500,ct=23,push=1000,psp=600); S('arrows','Стрелы','🏹','Arrows',t='hit',dmg=lv(48),r=3500,ct=20,waves=3,psp=1100); C[-1]['ic']='➶'
S('rage','Ярость','🍷','Rage',t='zone',r=3000,life=4500,rage=1,dmg=lv(70),ct=26); S('rocket','Ракета','🚀','Rocket',t='hit',dmg=lv(580),r=2000,ct=23,push=1800,psp=350)
add('BarrelGoblin'); S('goblin_barrel','Бочка с гоблинами','🪣','GoblinBarrel',t='barrel',u='BarrelGoblin',n=3,psp=400,dt=1100); S('freeze','Заморозка','🥶','Freeze',t='hit',dmg=lv(58),r=3000,ct=26,stun=3500,psp=0); S('lightning','Молния','🌩','Lightning',t='light',dmg=lv(413),r=3500,ct=25,n=3,stun=500)
S('zap','Разряд','⚡️','Zap',t='hit',dmg=lv(75),r=2500,ct=25,stun=500,psp=0); S('poison','Яд','☣️','Poison',t='zone',r=3500,life=8000,dps=lv(36),ct=22,slow=15); S('graveyard','Кладбище','⚰️','Graveyard',t='grave',u='Skeleton',r=3500,life=9000)
S('log','Бревно','🪵','Log',t='log',dmg=lv(105),lw=1950,len=10100,ct=13,push=700,psp=200); C[-1]['own']=1; S('tornado','Торнадо','🌪️','Tornado',t='zone',r=5500,life=1050,dps=lv(60),ct=30,pull=1); S('earthquake','Землетрясение','🌍','Earthquake',t='zone',r=3500,life=3000,dps=lv(32),bldp=350,ct=60,slow=50)
S('barb_barrel','Бочка с варваром','🍺','BarbLog',t='log',dmg=lv(84),lw=1300,len=4500,ct=100,psp=200,u='Barbarian'); C[-1]['own']=1; S('snowball','Гигантский снежок','⚪','Snowball',t='hit',dmg=lv(70),r=2500,ct=25,push=1800,slow3=3000,psp=800)
add('DeliveryRecruit'); S('royal_delivery','Королевская посылка','📦','RoyalDelivery',t='deliv',dmg=lv(150),r=3000,ct=100,u='DeliveryRecruit',n=1); C[-1]['own']=1
U['PrincessTower']=dict(hp=3052,dmg=109,hit=800,load=800,rng=7500,sight=7500,rad=1000,mass=99,depl=0,air=1,isb=1,psp=600)
U['KingTower']=dict(hp=4824,dmg=109,hit=1000,load=500,rng=7000,sight=7000,rad=1400,mass=99,depl=0,air=1,isb=1,psp=1000)
# урон башням у «Фризиков» и урон отдачи
missing={u.get(k) for u in U.values() for k in('sp','ds') if u.get(k)}-set(U); print('нет:',missing,file=sys.stderr)
out=['# Цифры карт 11-го уровня. Источник: RoyaleFish, data_16635 (Apache-2.0), см. NOTICE рядом. Время в мс, расстояние в тысячных клетки.']
for k,u in U.items(): out.append('U '+k+' '+' '.join(f'{a}={b}' for a,b in u.items()))
for c in C:
    c=dict(c); tr=c.pop('troops'); out.append('C '+c.pop('id')+'|'+c.pop('ru')+'|'+c.pop('ic')+'|'+str(c.pop('cost'))+'|'+c.pop('kind')+'|'+';'.join(f'{a},{b},{r}' for a,b,r in tr)+'|'+' '.join(f'{a}={b}' for a,b in c.items()))
open('cards.txt','w').write('\n'.join(out)+'\n'); print(len(U),len(C))
