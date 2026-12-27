# Номера карт, войск, снарядов и эффектов модели GolemSmash → assets/live/smash_names.txt. Запуск: python3 names.py model.onnx
import sys,json,onnxruntime as ort,os
A=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../../app/src/main/assets/')
o=ort.InferenceSession(sys.argv[1],providers=['CPUExecutionProvider']); m=json.loads(o.get_modelmeta().custom_metadata_map['crforge.metadata']); V=m['vocabulary']; ix={n:i for i,n in enumerate(V['names'])}; bx={n:i for i,n in enumerate(V['buff_names'])}
rd=lambda f:open(A+f,encoding='utf8').read().splitlines()
L=rd('duel/cards.txt')+rd('live/cards_extra.txt')
C=dict(spear_goblins='SpearGoblins',hog='HogRider',guards='SkeletonWarriors',sparky='ZapMachine',lumberjack='RageBarbarian',ice_golem='IceGolemite',dart_goblin='BlowdartGoblin',elite_barbarians='AngryBarbarians',executioner='AxeMan',bandit='Assassin',night_witch='DarkWitch',royal_ghost='Ghost',zappies='MiniSparkys',cannon_cart='MovingCannon',skeleton_barrel='SkeletonBalloon',flying_machine='DartBarrell',magic_archer='EliteArcher',ice_spirit='IceSpirits',fire_spirit='FireSpirits',collector='Elixir Collector',furnace='FirespiritHut',barb_barrel='BarbLog',archers='Archer',wall_breakers='Wallbreakers',mother_witch='WitchMother',rune_giant='GiantBuffer',spirit_empress='MergeMaiden',void='DarkMagic')
U=dict(ThreeMusk='ThreeMusketeer_Rework_Character_1',MotherWitch='WitchMother',RuneGiant='GiantBuffer',Goblinstein='goblinstein',GoblinsteinDoctor='goblinstein_doctor',PhoenixSmall='PhoenixNoRespawn',SpiritEmpress='MergeMaiden_Normal')
P=dict(PrincessTower='TowerPrincessProjectile',KingTower='KingProjectile',Archer='ArcherArrow',Minion='MinionSpit',Mortar='MortarProjectile',Witch='WitchProjectile',Bomber='BombSkeletonProjectile',BombTower='BombTowerProjectile',Musketeer='MusketeerProjectile',ThreeMusk='ThreeMusketeer_Rework_Projectile',BabyDragon='BabyDragonProjectile',Wizard='chr_wizardProjectile',Xbow='xbow_projectile',SpearGoblin='SpearGoblinProjectile',IceWizard='ice_wizardProjectile',RoyalGiant='RoyalGiantProjectile',Princess='PrincessProjectile',LavaHound='LavaHoundProjectile',LavaPups='LavaPupProjectile',FireSpirits='FireSpiritsProjectile',ZapMachine='ZapMachineProjectile',Bowler='BowlerProjectile',IceSpirits='IceSpiritsProjectile',MegaMinion='MegaMinionSpit',BlowdartGoblin='BlowdartGoblinProjectile',AxeMan='AxeManProjectile',MovingCannon='MovingCannonProjectile',DartBarrell='DartBarrellProjectile',EliteArcher='EliteArcherArrow',Hunter='HunterProjectile',RascalGirl='RascalGirlProjectile',ElectroDragon='ElectroDragonProjectile',Wallbreaker='WallbreakerProjectile',Firecracker='FirecrackerProjectile',SkeletonDragon='SkeletonDragonProjectile',ElectroSpirit='ElectroSpiritProjectile',GoblinDemolisher='GoblinDemolisherProjectile',Furnace_rework='Furnace_Rework_Projectile',ArcherQueen='ArcherQueenArrow',HealSpirit='HealSpiritProjectile',MotherWitch='VoodooProjectile',GoblinsteinDoctor='prj_goblinstein_doctor',LittlePrince='LittlePrinceProjectile',Cannon='TowerCannonball',Tesla='',SpiritEmpress='MergeMaidenProjectile_Mounted')
S=dict(fireball='FireballSpell',arrows='ArrowsSpell',rocket='RocketSpell',goblin_barrel='GoblinBarrelSpell',log='LogProjectileRolling',barb_barrel='BarbLogProjectileRolling',snowball='SnowballSpell',royal_delivery='RoyalDeliveryProjectile',poison='Poison',freeze='Freeze',rage='Rage',tornado='Tornado',earthquake='Earthquake',graveyard='Graveyard_rework',lightning='Lightning',void='DarkMagicAOE',zap='Zap',vines='Vines_AeO')
B=dict(stun='ZapFreeze',slow='IceWizardSlowDown',rage='Rage',freeze='Freeze')
out=[]; miss=[]
def put(k,a,n,T=ix):
    if n in T: out.append(f'{k} {a} {T[n]}')
    elif n: miss.append((k,a,n))
for l in L:
    if l.startswith('C '): k=l[2:].split('|')[0]; put('C',k,C.get(k) or ''.join(w.capitalize() for w in k.split('_')))
    if l.startswith('U '): u=l.split()[1]; put('U',u,U.get(u,u)); put('P',u,P.get(u,''))
for k,n in S.items(): put('S',k,n)
for k,n in B.items(): put('B',k,n,bx)
open(A+'live/smash_names.txt','w').write('\n'.join(out)+'\n'); print(len(out),'строк; нет в модели:',miss)
