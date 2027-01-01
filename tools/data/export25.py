# сеть имён на 107 ответов → порядок Zoom.NAMES приложения; export25.py сеть.pt имя.onnx
import sys,re,torch; import export as X; from bench_m import *; from pdata import IX,NONE
D='/home/claude/w/MergeTacticsAI/app/src/main/java/com/mergetacticsai/live/'; U=re.search(r'val UNITS = "(.*?)"\.split',open(D+'Names.kt',encoding='utf8').read(),re.S)[1].split(' '); NEW=set(re.findall(r'"(\w+)"',re.search(r'NEW = setOf\((.*?)\)',open(D+'Zoom.kt',encoding='utf8').read())[1])); order=[u for u in U if u not in NEW]; ix=[IX[u] for u in order]+[NONE]; print(len(ix),order[-6:])
d=torch.load(sys.argv[1]); d['o.weight']=d['o.weight'][ix]; d['o.bias']=d['o.bias'][ix]; torch.save(d,'/tmp/n25p.pt')
class P(Plain):
    def __init__(s): super().__init__(len(ix))
X.Plain=P; X.save('names','/tmp/n25p.pt',sys.argv[2])
