import android.graphics.Bitmap
import com.mergetacticsai.vision.*
import com.mergetacticsai.map.*
import java.io.*
/** Войска соперника: просмотр (foe), «Готовься» (rdy) и первые [a2] кадров боя (fgt). */
fun main(a:Array<String>){ val e=UnitEyes.parse(File(a[2]).readText()); val o=PrintWriter(a[1]); var fg=0; for(f in File(a[0]).listFiles()!!.sorted()){ val b=Bitmap.load(f.path); val ph=ScreenState.phase(b)
 if(ph!=ScreenState.Phase.FIGHT) fg=0; val back=ScreenState.backButton(b)
 val kind=if(back)"foe" else if(ph==ScreenState.Phase.READY)"rdy" else if(ph==ScreenState.Phase.FIGHT&&fg++<a[3].toInt())"fgt" else continue
 if(UnitPopup.isOpen(b)||ScreenState.rewardOpen(b)) continue
 val px=IntArray(b.width*b.height); b.getPixels(px,0,b.width,0,0,b.width,b.height); for(q in BarScanner.foes(px,b.width,b.height)) { val s=e.look(b,q.cx,q.cy); o.println("${f.name.filter{it.isDigit()}.take(6)} $kind ${q.cell?.let{it.row*5+it.col}?:-1} ${q.cx} ${q.cy} ${ScreenState.foeStars(b,q)} ${s.id?:"junk"} %.3f".format(java.util.Locale.US,s.sure)) } }; o.close() }
