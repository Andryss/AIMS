"""Reusable A4 layout for summary.json sections."""

from io import BytesIO
from pathlib import Path
from tempfile import NamedTemporaryFile
from xml.sax.saxutils import escape

from reportlab.graphics.shapes import Drawing, Rect
from reportlab.lib.colors import HexColor, white
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import Image, KeepTogether, Paragraph, SimpleDocTemplate, Spacer, Table


NAVY = HexColor("#142D46")
TEAL = HexColor("#08796D")
SLATE = HexColor("#496275")
LIGHT = HexColor("#E2EBEF")
MARGIN = 42
WIDTH = A4[0] - 2 * MARGIN


def register_fonts():
    for folder, regular, bold in (
        ("/usr/share/fonts/truetype/liberation2", "LiberationSans-Regular.ttf", "LiberationSans-Bold.ttf"),
        ("/System/Library/Fonts/Supplemental", "Arial.ttf", "Arial Bold.ttf"),
        ("/usr/share/fonts/truetype/dejavu", "DejaVuSans.ttf", "DejaVuSans-Bold.ttf"),
    ):
        if (Path(folder) / regular).exists() and (Path(folder) / bold).exists():
            pdfmetrics.registerFont(TTFont("Body", str(Path(folder) / regular)))
            pdfmetrics.registerFont(TTFont("Bold", str(Path(folder) / bold)))
            return
    raise RuntimeError("Установите Liberation Sans, Arial или DejaVu Sans для кириллицы")


def paragraph(value, size=11, color=NAVY, bold=False, **options):
    style = ParagraphStyle("text", fontName="Bold" if bold else "Body", fontSize=size,
                           leading=size * 1.32, textColor=color, **options)
    return Paragraph(escape(str(value)).replace("\n", "<br/>"), style)


def page_frame(canvas, doc):
    canvas.setFillColor(TEAL)
    canvas.setFont("Bold", 13)
    canvas.drawString(MARGIN, A4[1] - 43, "AIMS")
    canvas.setFillColor(SLATE)
    canvas.setFont("Body", 9)
    canvas.drawRightString(A4[0] - MARGIN, A4[1] - 42, "СВОДНЫЙ ОТЧЁТ О ТЕСТИРОВАНИИ")
    canvas.setStrokeColor(LIGHT)
    canvas.line(MARGIN, A4[1] - 54, A4[0] - MARGIN, A4[1] - 54)
    canvas.line(MARGIN, 44, A4[0] - MARGIN, 44)
    canvas.drawString(MARGIN, 27, "AIMS    /    " + doc.title)
    canvas.drawRightString(A4[0] - MARGIN, 27, str(doc.page))


def metrics(items):
    cells = [[paragraph(item["title"], 9, LIGHT),
              paragraph(item["value"], 16, white, True)] for item in items]
    return Table([cells], colWidths=[WIDTH / len(cells)] * len(cells), style=[
        ("BACKGROUND", (0, 0), (-1, -1), NAVY),
        ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
        ("LEFTPADDING", (0, 0), (-1, -1), 11),
        ("TOPPADDING", (0, 0), (-1, -1), 10),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 10),
    ])


def bar(value, total, width):
    drawing = Drawing(width, 10)
    drawing.add(Rect(0, 0, width, 10, fillColor=LIGHT, strokeColor=None))
    if value:
        drawing.add(Rect(0, 0, width * value / total, 10, fillColor=TEAL, strokeColor=None))
    return drawing


def progress(block):
    value, total = block["value"], block["total"]
    if total <= 0 or not 0 <= value <= total:
        raise ValueError(f"Недопустимое отношение: {value}/{total}")
    percent = f"{100 * value / total:.2f}".rstrip("0").rstrip(".").replace(".", ",")
    amount = f"{value} из {total} {block.get('unit', '')}".rstrip()
    header = Table([[paragraph(block["title"], 14, bold=True),
                     paragraph(f"{amount}     /     {percent} %", 14, TEAL, True, alignment=2)]],
                   colWidths=[WIDTH * 0.55, WIDTH * 0.45], style=[
                       ("LEFTPADDING", (0, 0), (-1, -1), 0),
                       ("RIGHTPADDING", (0, 0), (-1, -1), 0),
                   ])
    return [KeepTogether([header, Spacer(1, 5), bar(value, total, WIDTH)])]


def chart(block):
    if block["chart"] != "bar":
        raise ValueError(f"Неизвестный вид диаграммы: {block['chart']}")
    values = block["data"]
    maximum = block.get("maximum", max(values.values()))
    rows = []
    for label, value in values.items():
        if not 0 <= value <= maximum:
            raise ValueError(f"Значение вне шкалы диаграммы: {value}")
        scale = bar(value, maximum, WIDTH * 0.55)
        number = str(value).removesuffix(".0").replace(".", ",")
        amount = paragraph(number + block.get("unit", ""), 11, TEAL, True, alignment=2)
        rows.append([paragraph(label), scale, amount])
    return Table(rows, colWidths=[WIDTH * fraction for fraction in (0.28, 0.55, 0.17)], style=[
        ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
        ("LEFTPADDING", (0, 0), (-1, -1), 0),
        ("RIGHTPADDING", (0, 0), (-1, -1), 0),
    ])


def table(block):
    rows = [[paragraph(cell, 10, SLATE, True) for cell in block["columns"]]]
    for row in block["rows"]:
        if len(row) != len(rows[0]):
            raise ValueError("Число значений в строке не совпадает с числом столбцов")
        rows.append([paragraph(cell, 10.5) for cell in row])
    weights = block.get("widths", [1] * len(rows[0]))
    if len(weights) != len(rows[0]) or any(weight <= 0 for weight in weights):
        raise ValueError("Для каждого столбца нужна положительная ширина")
    widths = [WIDTH * weight / sum(weights) for weight in weights]
    return Table(rows, colWidths=widths, repeatRows=1, style=[
        ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
        ("BACKGROUND", (0, 0), (-1, 0), HexColor("#EFF4F6")),
        ("LINEBELOW", (0, 1), (-1, -1), 0.6, LIGHT),
        ("TOPPADDING", (0, 0), (-1, -1), 6),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 6),
    ])


def section(block, base):
    kind = block["type"]
    if kind == "progress":
        return progress(block)
    result = []
    if block.get("title"):
        result.append(paragraph(block["title"], 14, bold=True, keepWithNext=True, spaceAfter=7))
    if kind == "metrics":
        items = block["items"]
        for start in range(0, len(items), 5):
            result.append(metrics(items[start:start + 5]))
    elif kind == "table":
        result.append(table(block))
    elif kind == "chart":
        result.append(chart(block))
    elif kind == "image":
        path = (base / block["source"]).resolve()
        if not path.is_relative_to(base.resolve()):
            raise ValueError("Изображение должно находиться в каталоге сводки")
        result.append(Image(str(path), width=WIDTH, height=550, kind="proportional"))
    elif kind == "text":
        result.append(paragraph(block["text"], color=SLATE))
    elif kind == "conclusion":
        result.append(paragraph(block["text"], backColor=HexColor("#EDF6F4"), borderPadding=10,
                                leftIndent=10, rightIndent=10, spaceBefore=10, spaceAfter=10))
    else:
        raise ValueError(f"Неизвестный блок: {kind}")
    return result


def render(output, title, metadata, sections, base):
    register_fonts()
    stream = BytesIO()
    # SimpleDocTemplate adds six points of frame padding inside each margin.
    doc = SimpleDocTemplate(stream, pagesize=A4, title=title, author="AIMS",
                            leftMargin=MARGIN - 6, rightMargin=MARGIN - 6,
                            topMargin=62, bottomMargin=52)
    story = [paragraph(title, 25, bold=True), Spacer(1, 5),
             paragraph("     /     ".join(metadata), 10, SLATE)]
    for block in sections:
        story.append(Spacer(1, 17 if block.get("title") or block["type"] == "metrics" else 7))
        story.extend(section(block, base))
    doc.build(story, onFirstPage=page_frame, onLaterPages=page_frame)
    output.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(dir=output.parent, delete=False) as temp:
        temp.write(stream.getvalue())
    Path(temp.name).replace(output)
