use royalesim::state::{BattleConfig, BattleState};
use royalesim::card::CardDb; use royalesim::Team; use royalesim::fixed::Vec2;
use std::time::Instant;
fn main() {
    let db = CardDb::load_table(royalesim::state::CardTable::Client160635007Nov03).expect("table");
    let mk = ["MegaKnight","Wallbreakers","Bats","GoblinGang","Assassin","Miner","Zap","InfernoDragon"]; let hog = ["HogRider","Musketeer","IceGolemite","IceSpirits","Skeletons","Cannon","Fireball","Log"];
    let mut cfg = BattleConfig::with_cards(db); cfg.decks=[mk.iter().map(|s|s.to_string()).collect(),hog.iter().map(|s|s.to_string()).collect()]; cfg.shuffle_decks=true; cfg.command_delay_ticks=[20,20];
    let n: u64 = std::env::args().nth(1).and_then(|x|x.parse().ok()).unwrap_or(50);
    let run=|seed:u64| -> (u64,u64,u32,[u8;2],usize,Option<Team>) { let mut s=BattleState::try_new(seed,cfg.clone()).expect("new"); let mut r=seed.wrapping_mul(6364136223846793005)|1; let mut next=||{r^=r<<13;r^=r>>7;r^=r<<17;r}; let mut plays=0usize; let mut h=0u64;
        while !s.is_done() && s.tick_count()<8000 { if s.tick_count()%10==0 { for t in [Team::Blue,Team::Red] { if next()%2==0 { let slot=(next()%4) as usize; let x=(next()%18) as i32*18000+9000; let y0=(next()%16) as i32; let y=if t==Team::Blue {y0*18000+9000} else {(31-y0)*18000+9000}; if s.deploy_slot(t,slot,Vec2::new(x,y)).is_ok(){plays+=1;} } } } s.tick(); if s.tick_count()%100==0 {h=h.rotate_left(5)^s.state_hash();} }
        (h,s.state_hash(),s.tick_count(),s.crowns(),plays,s.winner()) };
    let t=Instant::now(); let mut ticks=0u64; let mut plays=0; let mut w=[0;3]; let mut v=vec![]; for g in 0..n { let r=run(1000+g); ticks+=r.2 as u64; plays+=r.4; w[match r.5 {Some(Team::Blue)=>0,Some(Team::Red)=>1,None=>2}]+=1; v.push((r.0,r.1)); }
    let e=t.elapsed().as_secs_f64(); println!("{n} боёв за {e:.2} с: {:.0} тиков/с, {:.1} боя/с на ядро, ходов на бой {}, исходы {w:?}",ticks as f64/e,n as f64/e,plays/n as usize);
    let same=(0..n.min(20)).filter(|&g|{let r=run(1000+g);(r.0,r.1)==v[g as usize]}).count(); println!("повтор с тем же seed: совпало {same} из {}",n.min(20));
    let mut s=BattleState::try_new(5,cfg.clone()).unwrap(); for _ in 0..600 {s.tick();} let t=Instant::now(); let b=s.save(); let a=t.elapsed(); let t=Instant::now(); let l=BattleState::load(&b).unwrap(); println!("снимок {} байт, сохранить {:?}, загрузить {:?}, хеш совпал {}",b.len(),a,t.elapsed(),l.state_hash()==s.state_hash());
}
