"""Reusable A4 layout for summary.json sections."""

from io import BytesIO
from math import ceil, floor, log10
from pathlib import Path
from tempfile import NamedTemporaryFile
from xml.sax.saxutils import escape

from reportlab.graphics.shapes import Circle, Drawing, Line, PolyLine, Rect, String
from reportlab.lib.colors import HexColor, white
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import Flowable, Image, KeepTogether, Paragraph, SimpleDocTemplate, Spacer, Table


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
    amount = block.get("amount") or f"{value} из {total} {block.get('unit', '')}".rstrip()
    header = Table([[paragraph(block["title"], 14, bold=True),
                     paragraph(f"{amount}     /     {percent} %", 14, TEAL, True, alignment=2)]],
                   colWidths=[WIDTH * 0.55, WIDTH * 0.45], style=[
                       ("LEFTPADDING", (0, 0), (-1, -1), 0),
                       ("RIGHTPADDING", (0, 0), (-1, -1), 0),
                   ])
    return [KeepTogether([header, Spacer(1, 5), bar(value, total, WIDTH)])]


def time_series(block, width=WIDTH, height=193):
    """Plot sampled series on a shared elapsed-time axis, leaving missing intervals blank."""
    series = block["series"]
    colors = [TEAL, HexColor("#C25723"), NAVY, HexColor("#8460A2"), HexColor("#407FC2")]
    legend = [[]]
    gap = 22
    for i, line in enumerate(series):
        item_width = 19 + pdfmetrics.stringWidth(line["label"], "Body", 9)
        if sum(item[2] + gap for item in legend[-1]) + item_width > width:
            legend.append([])
        legend[-1].append((line, colors[i % len(colors)], item_width))
    left, right, bottom = 31, width - 12, 27 + 15 * len(legend)
    top = bottom + height
    periods = block.get("periods", [])
    drawing = Drawing(width, top + (23 if any(title for _, _, title in periods) else 9))
    end = max(block["duration"], 1)
    peak = max(value for line in series for _, value in line["data"])
    step = max(1, ceil(peak / 4))
    magnitude = 10 ** floor(log10(step))
    step = ceil(step / magnitude) * magnitude

    def x(seconds):
        return left + (right - left) * seconds / end

    def label(px, py, text, anchor="middle"):
        drawing.add(String(px, py, text, fontName="Body", fontSize=9, fillColor=SLATE, textAnchor=anchor))

    for i in range(5):
        y = bottom + (top - bottom) * i / 4
        drawing.add(Line(left, y, right, y, strokeColor=LIGHT, strokeWidth=0.6))
        label(left - 5, y - 3, str(i * step), "end")
    ticks = 4 if width < WIDTH else 7
    tick = next((n for n in (1, 2, 5, 10, 15, 30, 60, 120, 300, 600) if n >= end / ticks), ceil(end / ticks))
    for seconds in range(0, int(end) + 1, tick):
        label(x(seconds), bottom - 14, f"{seconds} с")
    for start, stop, title in periods:
        if start > 0:
            drawing.add(Line(x(start), bottom, x(start), top, strokeColor=SLATE,
                             strokeDashArray=[2, 3], strokeWidth=0.6))
        if title and pdfmetrics.stringWidth(title, "Body", 9) < x(stop) - x(start) - 4:
            label(x((start + stop) / 2), top + 5, title)

    if "event" in block:
        at = x(block["event"]["time"])
        color = HexColor("#B43531")
        drawing.add(Line(at, bottom, at, top, strokeColor=color, strokeDashArray=[2, 2], strokeWidth=1))
        drawing.add(Circle(at, top, 2.4, strokeColor=None, fillColor=color))

    for i, row in enumerate(legend):
        cursor = (width - sum(item[2] for item in row) - gap * (len(row) - 1)) / 2
        y = 8 + (len(legend) - i - 1) * 15
        for line, color, item_width in row:
            drawing.add(Line(cursor, y, cursor + 14, y, strokeColor=color, strokeWidth=2,
                             strokeDashArray=[4, 2] if line.get("dashed") else None))
            label(cursor + 19, y - 3, line["label"], "start")
            cursor += item_width + gap
    for i, line in enumerate(series):
        color = colors[i % len(colors)]
        segments = []
        previous = None
        for seconds, value in line["data"]:
            if previous is None or seconds - previous > block["interval"] * 1.5:
                segments.append([])
            y = bottom + (top - bottom) * value / (4 * step)
            segments[-1].extend([x(seconds), y])
            previous = seconds
        for points in segments:
            if len(points) == 2:
                drawing.add(Circle(*points, 1.6, strokeColor=None, fillColor=color))
            else:
                drawing.add(PolyLine(points, strokeColor=color, strokeWidth=1.35, strokeLineJoin=1,
                                     strokeDashArray=[4, 2] if line.get("dashed") else None))
    return drawing


def line_chart(block, width, height):
    """Plot numeric measurements against a count, with an explicit zero baseline."""
    data = block["data"]
    left, right, bottom = 36, width - 15, 36
    drawing = Drawing(width, bottom + height + 8)
    maximum = max(1, max(x for x, _ in data))
    low = min(0, min(y for _, y in data))
    high = max(0, max(y for _, y in data))
    step = (high - low or 1) / 4
    magnitude = 10 ** floor(log10(step))
    step = ceil(step / magnitude) * magnitude
    low = floor(low / step) * step
    divisions = max(1, ceil((high - low) / step))

    def x_pos(x):
        return left + (right - left) * x / maximum

    def y_pos(y):
        return bottom + height * (y - low) / (divisions * step)

    for i in range(divisions + 1):
        value = low + i * step
        y = y_pos(value)
        drawing.add(Line(left, y, right, y, strokeColor=LIGHT, strokeWidth=0.6))
        drawing.add(String(left - 5, y - 3, f"{value:g}".replace(".", ","), fontName="Body",
                           fontSize=9, fillColor=SLATE, textAnchor="end"))
    ticks = min(5, maximum)
    for i in range(ticks + 1):
        x = round(i * maximum / ticks)
        drawing.add(String(x_pos(x), bottom - 14, str(x), fontName="Body",
                           fontSize=9, fillColor=SLATE, textAnchor="middle"))
    drawing.add(String((left + right) / 2, 5, block["xLabel"], fontName="Body",
                       fontSize=9, fillColor=SLATE, textAnchor="middle"))
    points = [(x_pos(x), y_pos(y)) for x, y in data]
    drawing.add(PolyLine([v for pair in points for v in pair], strokeColor=TEAL, strokeWidth=1.5))
    if len(points) <= 12:
        for x, y in points:
            drawing.add(Circle(x, y, 2, strokeColor=None, fillColor=TEAL))
    return drawing


def chart(block, width=WIDTH, height=193):
    """Render a chart; bar widths optionally set relative label/bar/value column sizes."""
    if block["chart"] == "time_series":
        return time_series(block, width, height)
    if block["chart"] == "line":
        return line_chart(block, width, height)
    if block["chart"] != "bar":
        raise ValueError(f"Неизвестный вид диаграммы: {block['chart']}")
    values = block["data"]
    maximum = block.get("maximum", max(values.values()))
    weights = block.get("widths", [0.28, 0.55, 0.17])
    if len(weights) != 3 or any(weight <= 0 for weight in weights):
        raise ValueError("Для диаграммы нужны три положительные ширины столбцов")
    columns = [width * weight / sum(weights) for weight in weights]
    rows = []
    for label, value in values.items():
        if not 0 <= value <= maximum:
            raise ValueError(f"Значение вне шкалы диаграммы: {value}")
        scale = bar(value, maximum, columns[1])
        number = str(value).removesuffix(".0").replace(".", ",")
        amount = paragraph(number + block.get("unit", ""), 11, TEAL, True, alignment=2)
        rows.append([paragraph(label), scale, amount])
    return Table(rows, colWidths=columns, style=[
        ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
        ("LEFTPADDING", (0, 0), (-1, -1), 0),
        ("RIGHTPADDING", (0, 0), (-1, -1), 0),
    ])


def table(block):
    highlights = block.get("highlightColumns", [])
    rows = [[paragraph(cell, 10, TEAL if j in highlights else SLATE, True)
             for j, cell in enumerate(block["columns"])]]
    for i, row in enumerate(block["rows"]):
        if len(row) != len(rows[0]):
            raise ValueError("Число значений в строке не совпадает с числом столбцов")
        is_total = block.get("totalRow", False) and i == len(block["rows"]) - 1
        rows.append([paragraph(cell, 10.5, bold=is_total) for cell in row])
    weights = block.get("widths", [1] * len(rows[0]))
    if len(weights) != len(rows[0]) or any(weight <= 0 for weight in weights):
        raise ValueError("Для каждого столбца нужна положительная ширина")
    widths = [WIDTH * weight / sum(weights) for weight in weights]
    header = 0
    style = []
    if "cellPadding" in block:
        style.extend([(side, (0, 0), (-1, -1), block["cellPadding"])
                      for side in ("LEFTPADDING", "RIGHTPADDING")])
    if block.get("repeatTitle"):
        rows.insert(0, [paragraph(block["title"], 14, bold=True)] + [""] * (len(widths) - 1))
        header = 1
        style.extend([("SPAN", (0, 0), (-1, 0)), ("LEFTPADDING", (0, 0), (0, 0), 0)])
    if block.get("totalRow") and len(block["rows"]) > 1:
        style.append(("NOSPLIT", (0, -2), (-1, -1)))
    return Table(rows, colWidths=widths, repeatRows=header + 1, style=style + [
        ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
        ("BACKGROUND", (0, header), (-1, header), HexColor("#EFF4F6")),
        *[("BACKGROUND", (j, header), (j, header), HexColor("#DDF1EC")) for j in highlights],
        ("LINEBELOW", (0, header + 1), (-1, -1), 0.6, LIGHT),
        ("TOPPADDING", (0, 0), (-1, -1), block.get("verticalPadding", 6)),
        ("BOTTOMPADDING", (0, 0), (-1, -1), block.get("verticalPadding", 6)),
    ])


class AngledLabel(Flowable):
    def __init__(self, text):
        super().__init__()
        self.text = text
        self.height = pdfmetrics.stringWidth(text, "Bold", 9.4) * 0.87 + 12

    def draw(self):
        self.canv.setFillColor(NAVY)
        self.canv.setFont("Bold", 9.4)
        self.canv.translate(-2, 6)
        self.canv.rotate(-60)
        self.canv.drawRightString(0, 0, self.text)


def matrix(block):
    colors = {
        "allow": ("#D7F1E9", "#046650"), "denied": ("#E9EEF4", "#42566A"),
        "login": ("#FCEDD2", "#815309"), "other": ("#E4EDFC", "#294A83"),
        "missing": ("#F3F5F7", "#52657B"), "mismatch": ("#FDE0DD", "#A1201A"),
    }
    first, *labels = block["columns"]
    rows = [[paragraph(first, 10, SLATE, True), *[AngledLabel(label) for label in labels]]]
    style = [
        ("VALIGN", (0, 0), (-1, 0), "BOTTOM"), ("VALIGN", (0, 1), (-1, -1), "MIDDLE"),
        ("ALIGN", (1, 0), (-1, -1), "CENTER"), ("FONTNAME", (1, 1), (-1, -1), "Bold"),
        ("LEFTPADDING", (1, 0), (-1, -1), 0), ("RIGHTPADDING", (1, 0), (-1, -1), 0),
        ("TOPPADDING", (0, 1), (-1, -1), 6), ("BOTTOMPADDING", (0, 1), (-1, -1), 6),
        ("BACKGROUND", (0, 1), (0, -1), HexColor("#F6F9FB")),
        ("INNERGRID", (0, 1), (-1, -1), 1.2, white), ("LINEABOVE", (0, 1), (-1, 1), 0.7, LIGHT),
    ]
    for i, (name, *cells) in enumerate(block["rows"], 1):
        rows.append([paragraph(name, 10), *[value for value, _ in cells]])
        for j, (_, tone) in enumerate(cells, 1):
            bg, fg = colors[tone]
            style.extend([("BACKGROUND", (j, i), (j, i), HexColor(bg)),
                          ("TEXTCOLOR", (j, i), (j, i), HexColor(fg))])
    widths = [174] + [(WIDTH - 174) / len(labels)] * len(labels)
    result = [Table(rows, colWidths=widths, repeatRows=1, style=style)]
    legend = block["legend"]
    for start in range(0, len(legend), 3):
        items = []
        widths = []
        style = [("VALIGN", (0, 0), (-1, -1), "MIDDLE")]
        for code, tone, text in legend[start:start + 3]:
            bg, fg = colors[tone]
            col = len(items)
            items.extend([paragraph(code, 9.5, HexColor(fg), True, alignment=1), paragraph(text, 10, SLATE)])
            widths.extend([32, pdfmetrics.stringWidth(text, "Body", 10) + 22])
            style.append(("BACKGROUND", (col, 0), (col, 0), HexColor(bg)))
        result.extend([Spacer(1, 9), Table([items], colWidths=widths, style=style)])
    return result


def section(block, base):
    kind = block["type"]
    if kind == "progress":
        return progress(block)
    result = []
    if block.get("title") and not block.get("repeatTitle"):
        result.append(paragraph(block["title"], 14, bold=True, keepWithNext=True, spaceAfter=7))
    if kind == "metrics":
        items = block["items"]
        for start in range(0, len(items), 5):
            result.append(metrics(items[start:start + 5]))
    elif kind == "table":
        result.append(table(block))
    elif kind == "matrix":
        result.extend(matrix(block))
    elif kind == "chart":
        result.append(chart(block))
    elif kind == "chart_row":
        charts = block["charts"]
        width = WIDTH / len(charts)
        cells = [[paragraph(item["title"], 10, SLATE, True, alignment=1),
                  paragraph(item["text"], 10, SLATE, alignment=1) if "text" in item
                  else chart(item, width - 10, block.get("height", 52))] for item in charts]
        result.append(Table([cells], colWidths=[width] * len(charts), style=[
            ("VALIGN", (0, 0), (-1, -1), "TOP"),
            ("LEFTPADDING", (0, 0), (-1, -1), 5),
            ("RIGHTPADDING", (0, 0), (-1, -1), 5),
        ]))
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
    heading = title.replace(" (", "\n(", 1) if pdfmetrics.stringWidth(title, "Bold", 25) > WIDTH else title
    story = [paragraph(heading, 25, bold=True), Spacer(1, 5),
             paragraph("     /     ".join(metadata), 10, SLATE)]
    for block in sections:
        story.append(Spacer(1, 17 if block.get("title") or block["type"] == "metrics" else 7))
        story.extend(section(block, base))
    doc.build(story, onFirstPage=page_frame, onLaterPages=page_frame)
    output.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(dir=output.parent, delete=False) as temp:
        temp.write(stream.getvalue())
    Path(temp.name).replace(output)
