"""Dibuja el ícono y el logotipo de Butaca en todos los tamaños que usa la app.
Uso: pip install cairosvg pillow && python branding/generar.py"""
import io, pathlib
import cairosvg
from PIL import Image

SRC = pathlib.Path(__file__).resolve().parent.parent / "composeApp/src"
RES, DRAW = SRC / "androidMain/res", SRC / "commonMain/composeResources/drawable"
# tapiz, tapiz claro, brazos, fondo
COLORS = {
    "": ("#B3243B", "#E0485C", "#F2B84B", "#17101F"),
    "arctic_blue": ("#2C6E9B", "#62ACD8", "#DCEFF9", "#0C1822"),
    "emerald": ("#1C7A55", "#45B585", "#E9D9A0", "#0B1A14"),
    "rose_gold": ("#B0667A", "#E19BAA", "#F6DCD2", "#211318"),
    "copper": ("#9A4E27", "#D07D4B", "#F3CFA6", "#1C110B"),
    "graphite": ("#4C525C", "#858D99", "#D9DDE3", "#121418"),
    "gold": ("#A87B16", "#DDB347", "#FFF0BF", "#1A1406"),
}

def seat(main, light, arm):
    """Una butaca de cine de frente, en un lienzo de 100x100."""
    return f'''
<path d="M27 58V31q0-15 15-15h16q15 0 15 15v27z" fill="{main}"/>
<path d="M35 52V34q0-10 10-10h10q10 0 10 10v18z" fill="{light}"/>
<rect x="25" y="55" width="50" height="17" rx="7" fill="{light}"/>
<rect x="25" y="66" width="50" height="10" rx="5" fill="{main}"/>
<rect x="14" y="46" width="13" height="32" rx="6.5" fill="{arm}"/>
<rect x="73" y="46" width="13" height="32" rx="6.5" fill="{arm}"/>
<rect x="29" y="75" width="7" height="10" rx="3" fill="{arm}"/>
<rect x="64" y="75" width="7" height="10" rx="3" fill="{arm}"/>'''

def render(body, w, h, view):
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{view}">{body}</svg>'
    return Image.open(io.BytesIO(cairosvg.svg2png(svg.encode(), output_width=w, output_height=h))).convert("RGBA")

def icon(c, size, scale, bg=None, shape="square"):
    off = 50 - 50 * scale
    back = ""
    if bg:
        back = f'<rect width="100" height="100" fill="{bg}"/>' if shape == "square" else f'<circle cx="50" cy="50" r="50" fill="{bg}"/>'
    return render(f'{back}<g transform="translate({off} {off}) scale({scale})">{seat(*c)}</g>', size, size, "0 0 100 100")

def save(img, path):
    if path.suffix == ".webp":
        img.save(path, lossless=True)
    else:
        img.save(path)

for key, (main, light, arm, bg) in COLORS.items():
    c, sfx = (main, light, arm), f"_{key}" if key else ""
    for density, k in (("mdpi", 1), ("hdpi", 1.5), ("xhdpi", 2), ("xxhdpi", 3), ("xxxhdpi", 4)):
        d = RES / f"mipmap-{density}"
        save(icon(c, int(48 * k), .8, bg).convert("RGB"), d / f"ic_launcher{sfx}.webp")
        save(icon(c, int(108 * k), .56), d / f"ic_launcher{sfx}_foreground.webp")
        if not key:
            save(icon(c, int(48 * k), .7, bg, "circle"), d / "ic_launcher_round.webp")
            save(icon(("#fff", "#ffffffb0", "#fff"), int(108 * k), .56), d / "ic_launcher_monochrome.webp")
    save(icon(c, 770, .6), RES / f"drawable-nodpi/ic_splash_logo{sfx}.webp")
    save(icon(c, 256, .8, bg).convert("RGB"), DRAW / f"app_icon_{key or 'original'}.png")
    word = render(f'<g transform="translate(-20 4) scale(3.3)">{seat(*c)}</g>'
                  f'<text x="318" y="238" font-family="Poppins" font-weight="bold" font-size="200" fill="#fff">Butaca</text>',
                  1085, 344, "0 0 1085 344")
    for name in ([f"app_logo_wordmark_{key}"] if key else ["app_logo_wordmark", "app_logo_wordmark_original"]):
        save(word, DRAW / f"{name}.png")
    if not key:
        save(icon(c, 588, .8), DRAW / "launch_symbol.png")
