import android.graphics.Bitmap
import com.mergetacticsai.vision.*
import com.mergetacticsai.map.*
import java.io.*
/** вырезки: запись, кадр, место (0-39 клетка своя 20-39, чужая 0-19; 100+слот), cx, cy, звёзды, фаза */
fun main(a:Array<String>){ val o=PrintWriter(a[1]); for(f in File(a[0]).listFiles()!!.sorted()){ val b=Bitmap.load(f.path); val ph=ScreenState.phase(b); if(ph==ScreenState.Phase.NONE||UnitPopup.isOpen(b)||ScreenState.rewardOpen(b)) continue
 val n=f.name.substring(2,8); val back=ScreenState.backButton(b); val st=ScreenState.field(b); val bs=ScreenState.benchStars(b)
 if(ph==ScreenState.Phase.DEPLOY&&!back){ for(q in BitmapBars.field(b)) o.println("$n own ${q.cell.row*5+q.cell.col} ${q.cx} ${q.cy} ${st[q.cell]?:0}"); for((i,c) in ScreenState.benchBoxes(b)) o.println("$n own ${100+i} ${c.first} ${c.second} ${bs[i]}") }
 if(back||ph==ScreenState.Phase.READY){ val px=IntArray(b.width*b.height); b.getPixels(px,0,b.width,0,0,b.width,b.height); for(q in BarScanner.foes(px,b.width,b.height)) if(q.cell!=null) o.println("$n ${if(back)"foe" else "rdy"} ${q.cell!!.row*5+q.cell!!.col} ${q.cx} ${q.cy} ${ScreenState.foeStars(b,q)}") } }; o.close() }
