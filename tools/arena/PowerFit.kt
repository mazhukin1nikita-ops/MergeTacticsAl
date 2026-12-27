import com.mergetacticsai.map.*
import java.util.concurrent.*
/** Сила состава одним числом: логистическая модель по боям случайных составов. Вес войска по звёздам + вес уровней свойств. */
val POOL0=S12.troops.indices.filter{!S12.troops[it].quest}; val TN=S12.troops.size; val NF=TN*4+12*4
fun cellsFor(u:IntArray,n:Int,f:Int,r:Rng):IntArray{ val used=BooleanArray(20); val o=IntArray(n)
 for(i in 0 until n){ val rg=S12.troops[u[i]].range>1; val cols=when(f){0->intArrayOf(0,4,1,3,2);1->intArrayOf(2,1,3,0,4);else->intArrayOf(r.int(5),r.int(5),r.int(5),r.int(5),r.int(5),0,1,2,3,4)}
  val rows=if(rg) intArrayOf(3,2,1,0) else if(f==2) intArrayOf(r.int(2),0,1,2,3) else intArrayOf(0,1,2,3); var c=-1; loop@ for(a in rows) for(b in cols) if(!used[a*5+b]){c=a*5+b;break@loop}; used[c]=true;o[i]=c }; return o }
/** Половина составов собрана вокруг одного свойства: иначе высокие уровни почти не встречаются. */
val BYT=S12.T.values().map{t->POOL0.filter{S12.troops[it].a==t||S12.troops[it].b==t}}
fun rndTeam(r:Rng,n:Int,lvl:Float):Team{ val foc=if(r.int(2)==0) r.int(12) else -1; val u=IntArray(n); for(i in 0 until n){ var x:Int; do x=if(foc>=0&&r.float()<.6f) BYT[foc][r.int(BYT[foc].size)] else POOL0[r.int(POOL0.size)] while(r.int(10)>0 && (0 until i).any{u[it]==x}); u[i]=x }
 val s=IntArray(n){ val q=lvl+r.range(-1f,1f); (q+.5f).toInt().coerceIn(1,4) }; return Team(u,s,cellsFor(u,n,r.int(3),r)) }
fun feats(t:Team,out:IntArray):Int{ var k=0; val cnt=IntArray(12); var seen=0L; for(i in 0 until t.size){ out[k++]=t.unit[i]*4+t.star[i]-1; val b=1L shl t.unit[i]; if(seen and b==0L){ seen=seen or b; cnt[S12.troops[t.unit[i]].a.ordinal]++; cnt[S12.troops[t.unit[i]].b.ordinal]++ } }; for(x in 0..11){ val q=minOf(3,cnt[x]/2); if(q>0) out[k++]=TN*4+x*4+q }; return k }
object PowerFit{ @JvmStatic fun main(a:Array<String>){ val total=a[0].toInt(); val th=2; val data=Array(th){ArrayList<IntArray>()}; val res=Array(th){ArrayList<Float>()}
 val t0=System.currentTimeMillis(); val ts=(0 until th).map{q->Thread{ val r=Rng(100L+q+(a.getOrNull(1)?.toLong()?:0)); val b=Battle(500L+q); val ru=Rules(); val f=IntArray(40)
  repeat(total/th){ val n=2+r.int(6); val l=1f+r.float()*2.4f; val x=rndTeam(r,n,l); val y=rndTeam(r,(n+r.int(3)-1).coerceIn(2,7),l+r.range(-.35f,.35f)); val w=b.fight(x,y,ru.random(r)); val k=feats(x,f); val d=f.copyOf(k); val k2=feats(y,f); data[q].add(d); data[q].add(f.copyOf(k2)); res[q].add(w) } }.also{it.start()}}; ts.forEach{it.join()}
 println("боёв $total за ${(System.currentTimeMillis()-t0)/1000} с")
 val W=DoubleArray(NF); val G=DoubleArray(NF){1e-6}
 fun s(d:IntArray)=d.sumOf{W[it]}
 val hold=total/th/10
 for(ep in 0 until 6){ for(q in 0 until th) for(i in hold until res[q].size){ val x=data[q][2*i]; val y=data[q][2*i+1]; val p=1/(1+Math.exp(-(s(x)-s(y)))); val g=res[q][i]-p; for(j in x){ val gg=g-1e-5*W[j]; G[j]+=gg*gg; W[j]+=.3*gg/Math.sqrt(G[j]) }; for(j in y){ val gg=-g-1e-5*W[j]; G[j]+=gg*gg; W[j]+=.3*gg/Math.sqrt(G[j]) } }
  var ok=0; var n=0; var ll=0.0; for(q in 0 until th) for(i in 0 until hold){ val d=s(data[q][2*i])-s(data[q][2*i+1]); val p=(1/(1+Math.exp(-d))).coerceIn(1e-4,1-1e-4); val w=res[q][i]; if(w!=.5f){ n++; if((d>0)==(w>.5f)) ok++ }; ll-=w*Math.log(p)+(1-w)*Math.log(1-p) }; println("эпоха $ep: угадано на отложенных %.1f%%, logloss %.3f".format(100.0*ok/n,ll/(hold*th))) }
 val sb=StringBuilder(); for(i in 0 until TN) sb.append(S12.troops[i].id+" "+(0..3).joinToString(" "){"%.3f".format(java.util.Locale.US,W[i*4+it])}+"\n"); for(x in S12.T.values()) sb.append(x.name+" "+(1..3).joinToString(" "){"%.3f".format(java.util.Locale.US,W[TN*4+x.ordinal*4+it])}+"\n"); java.io.File(a.getOrElse(2){"power.txt"}).writeText(sb.toString()); println(sb) } }
