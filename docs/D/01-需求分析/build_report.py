"""从 Hark 初稿、UML 图和内嵌 Salt 源构建新报告与图源包。用法：python build_report.py 初稿路径 输出目录"""
from pathlib import Path
import re, sys, io
from zipfile import ZipFile, ZIP_DEFLATED
from PIL import Image
from docx import Document
from docx.shared import Cm, Pt, RGBColor
from docx.oxml import OxmlElement
from docx.oxml.ns import qn

root=Path(__file__).resolve().parent
out=Path(sys.argv[2])
out.mkdir(parents=True,exist_ok=True)
d=Document(sys.argv[1])
ps=d.paragraphs
ts=d.tables
sec=d.sections[0]
sec.page_width=Cm(21)
sec.page_height=Cm(29.7)
sec.left_margin=sec.right_margin=Cm(2)
sec.top_margin=sec.bottom_margin=Cm(1.8)
sec.header_distance=sec.footer_distance=Cm(.8)
def node(tag,**attrs):
    el=OxmlElement('w:'+tag)
    for k,v in attrs.items():el.set(qn('w:'+k),str(v))
    return el
def font(r,size,b=False,col='192F41'):
    r.font.name='Arial'
    r.font.size=Pt(size)
    r.bold=b
    r.font.color.rgb=RGBColor.from_string(col)
    r._element.get_or_add_rPr().rFonts.set(qn('w:eastAsia'),'微软雅黑' if b else '宋体')
def fmt(p,size=11,b=False,align=0,before=0,after=4,line=1.25,col='192F41'):
    p.alignment=align
    f=p.paragraph_format
    f.space_before=Pt(before)
    f.space_after=Pt(after)
    f.line_spacing=line
    f.first_line_indent=Pt(0)
    f.left_indent=Pt(0)
    f.right_indent=Pt(0)
    f.keep_with_next=False
    for r in p.runs:font(r,size,b,col)
def title(p,s):
    p.text=s
    fmt(p,10.5,True,1,7,5)
    p.paragraph_format.keep_with_next=True
def normalize(s):
    s=re.sub(r'UC-D0([1-7])',r'D-UC0\1',s)
    return re.sub(r'D0([1-7])',r'D-F0\1',s)
def drop(p):p._p.getparent().remove(p._p)
head=sec.header.paragraphs[0]
head.text='软件系统开发实践     /     需求分析                                           D 组员    ·    健康趋势与报告'
fmt(head,9,col='526D80')
foot=sec.footer.paragraphs[0]
foot.text='第 5 组     /     选题 10                                     需求评审稿                                      '
foot._p.append(node('fldSimple',instr='PAGE'))
fmt(foot,9,col='526D80')
names=['查询健康数据','统计健康数据','分析健康趋势','分析异常记录','生成健康建议报告','推送健康报告','查看健康报告']
triggers=['医生打开健康数据查询页。','医生选定老人、时段和指标，要求查看统计摘要。','医生选择按日或按周查看趋势。','医生请求查看所选时段的异常分布。','医生点击“生成报告草稿”。','医生选择一份已发布的报告并发起推送。','用户进入报告列表或打开报告通知。']
nf=['P04、S02、S04','P05、R01、S02','P05、R01、S02','S02、R01','P03、S02、S04','P01、S02、S04','S02、S04']
ps[0].text='健康趋势分析与报告模块需求分析'
ps[1].text='第 10 题　基于多源数据融合的社区智慧养老健康监测平台　｜　D 组员'
ps[20].text='家庭医生参与七个用例。老人和家属均为普通用户，按各自权限查看报告。A、B、C 是平台内部模块，不列为外部参与者。生成报告时包含统计和异常分析。医生可在报告发布后单独发起推送。'
ps[19].text='图例　实线表示参与，虚线箭头指向被包含的用例。'
ps[32].text='图中列出主要成员。实线表示关联，虚线表示依赖。每份报告可对应零条或多条推送记录，每条记录只属于一份报告。'
ps[58].text='图 3-1 至图 3-3 中的姓名和数值均为示例。可编辑图源见配套图源包。'
for i,p in enumerate(ps):
    if i in [49,52,55]:drop(p);continue
    if p._p.xpath('.//w:drawing'):continue
    if normalize(p.text)!=p.text:p.text=normalize(p.text)
    if p.style.name.startswith('Heading'):
        level=int(p.style.name[-1])
        fmt(p,[0,16,13,12][level],True,0,9,5)
        p.paragraph_format.keep_with_next=True
    elif i==0:fmt(p,19,True,0,4,7)
    elif i==1:fmt(p,10.5,False,0,0,9)
    elif i in [19,32,58]:fmt(p,9.5,False,0,3,4,col='425C70')
    else:fmt(p,10.5 if i==2 else 11,False,0,0,5,1.3)
for i in [13,15,21,23,24,25,26,27,28,29,33,37,41,59,65,73]:
    ps[i].paragraph_format.page_break_before=True
for i,s in {14:'表 1-1　D 模块功能需求点列表',34:'表 1-9　边界类及其成员',35:'表 1-10　控制类及其成员',36:'表 1-11　实体类及其成员',39:'表 2-1　系统性能与安全需求（建议目标）',61:'表 3-1　外部接口需求点列表'}.items():title(ps[i],s)
for i in range(1,8):title(ps[21+i],f'表 1-{i+1}　D-UC0{i}　{names[i-1]}')
for i,s in [(13,'表 3-2　模块间协作接口（待确认）'),(14,'表 5-1　需求阶段 AI 使用说明')]:
    p=d.add_paragraph()
    ts[i]._tbl.addprevious(p._p)
    title(p,s)
captions=['图 1-1　健康趋势分析与报告用例图','图 1-2　健康趋势分析与报告分析类图','图 3-1　趋势分析页（家庭医生，D-F02 至 D-F04）','图 3-2　报告生成与推送页（家庭医生，D-F05、D-F06）','图 3-3　报告查看页（老人及家属，D-F07）']
with ZipFile(out/'D组员图源包.zip','w',ZIP_DEFLATED) as z:
    for path in (root/'UML').glob('D0*.*'):
        if path.suffix in ['.png','.puml']:z.write(path,'UML/'+path.name)
    for j,i in enumerate([17,30,50,53,56]):
        p=ps[i]
        rid=p._p.xpath('.//a:blip')[0].get(qn('r:embed'))
        blob=d.part.related_parts[rid].blob
        if j<2:
            blob=next((root/'UML').glob(f'D0{j+1}*.png')).read_bytes()
        else:
            stem='界面原型/'+['趋势分析','报告生成与推送','报告查看'][j-2]
            src=Image.open(io.BytesIO(blob)).info['plantuml'].split('@endsalt')[0]+'@endsalt\n'
            z.writestr(stem+'.puml',src.encode())
            z.writestr(stem+'.png',blob)
        p.clear()
        p.add_run().add_picture(io.BytesIO(blob),width=Cm([16.8,17,17,15,12][j]))
        fmt(p,10,False,1,6,1,1.0)
        p.paragraph_format.keep_with_next=True
        if j==3:p.paragraph_format.page_break_before=True
        ps[i+1].text=captions[j]
        fmt(ps[i+1],10.5,True,1,3,6)
        if j<2:d.part.drop_rel(rid)
for i in range(1,8):
    ts[0].cell(i,1).text=names[i-1]
    t=ts[i]
    rows=[[c.text for c in r.cells] for r in t.rows]
    old=dict(rows[1:])
    main=old['主流程'].replace('系统包含执行','系统调用')
    def steps(s):return re.sub(r'；(?=\d+[a-z]?\.)','\n',s)
    data=[('项目',f'D-UC0{i}　{names[i-1]}'),('对应功能',f'D-F0{i}'),('用例描述',ts[0].cell(i,3).text),('主要参与者',old['参与者']),('优先级','待小组确认'),('非功能需求',nf[i-1]),('前置条件',old['前置条件']),('触发条件',triggers[i-1]),('主事件流',steps(main)),('可选事件流',steps(old['备选流程'])),('后置条件',old['后置条件'])]
    data.extend((k,v) for k,v in rows[1:] if k in ['说明','依赖'])
    while len(t.rows)<len(data):t.add_row()
    for r,vals in zip(t.rows,data):
        for c,v in zip(r.cells,vals):c.text=v
ts[14].cell(1,1).text+='。另使用 Codex 辅助校对图表，模型版本待核实。'
ts[14].cell(4,1).text='Hark 起草原文及五幅图。Codex 对照课件整理 UML、用例字段、图表编号与版式。待组员核验。'
widths={0:[1.55,2.15,1.6,3.95,3.45,4.3],8:[3.3,7.3,6.4],9:[3.3,7.3,6.4],10:[3.3,7.3,6.4],11:[1.1,2.35,1.25,1.4,2.9,3.45,2.85,1.7],12:[1.1,2.3,2.8,2.45,3.25,2.5,2.6],13:[1.1,2.4,3.5,4.3,3.35,2.35]}
for i,t in enumerate(ts):
    w=widths.get(i,[3.3,13.7])
    t.autofit=False
    t.alignment=1
    pr=t._tbl.tblPr
    for k in ['tblBorders','tblCellMar','tblW','tblInd','tblLook']:
        for e in pr.findall(qn('w:'+k)):pr.remove(e)
    pr.append(node('tblW',w=9638,type='dxa'))
    borders=node('tblBorders')
    for side in ['top','bottom','left','right','insideH','insideV']:
        borders.append(node(side,val='single',sz=7 if side in ('top','bottom') else 4,color='8098A9'))
    pr.append(borders)
    m=node('tblCellMar')
    for side in ['top','bottom','left','right']:m.append(node(side,w=115 if 1<=i<=7 else 55 if i in [0,11,12,13] else 65,type='dxa'))
    pr.append(m)
    for col,n in zip(t.columns,w):col.width=Cm(n)
    for a,row in enumerate(t.rows):
        tr=row._tr.get_or_add_trPr()
        tr.append(node('cantSplit'))
        if not a:tr.append(node('tblHeader'))
        for b,c in enumerate(row.cells):
            c.width=Cm(w[b])
            c.vertical_alignment=1
            cp=c._tc.get_or_add_tcPr()
            for el in cp.findall(qn('w:shd')):cp.remove(el)
            cp.append(node('shd',fill='D9E6F0' if not a else 'EEF4F8' if b==0 else 'FFFFFF'))
            for p in c.paragraphs:
                s=normalize(p.text)
                if s!=p.text:p.text=s
                p.style='Normal'
                fmt(p,11 if 1<=i<=7 else 9 if i in [0,11,12,13] else 9.5 if i in [8,9,10] else 10,not a or not b,1 if not a or not b else 0,0,0,1.3 if 1<=i<=7 else 1.13)
from copy import deepcopy
perf=ts[11]._tbl
security=deepcopy(perf)
for r in perf.findall(qn('w:tr'))[9:]:perf.remove(r)
for r in security.findall(qn('w:tr'))[1:9]:security.remove(r)
perf.addnext(security)
subtitle=d.add_paragraph()
security.addprevious(subtitle._p)
title(ps[39],'表 2-1　并发一致性与接口性能需求（建议目标）')
title(subtitle,'表 2-2　安全与数据精度需求（建议目标）')
subtitle.paragraph_format.page_break_before=True
perf.addnext(ps[40]._p)
ps[40].paragraph_format.space_before=Pt(6)
for p in ps:
    if p._p.xpath('./w:pPr/w:numPr'):
        p.paragraph_format.left_indent=Cm(.65)
        p.paragraph_format.first_line_indent=Cm(-.65)
sec.footer.paragraphs[0].paragraph_format.keep_with_next=False
d.save(out/'D组员第一阶段需求分析-图表规范版.docx')
