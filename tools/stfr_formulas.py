"""Build transparent book plates with Matplotlib MathText (no game dependency)."""
from pathlib import Path
from matplotlib import use
use("Agg")
from matplotlib.figure import Figure
from matplotlib.backends.backend_agg import FigureCanvasAgg

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/hbmstfr/books/math"
FORMULAS = {
    "amount": r"n_i = V_i\,k_i",
    "share": r"N=\sum_i n_i,\qquad x_i=\frac{n_i}{N}",
    "pressure": r"\rho=10\sum_i n_i w_i,\qquad P=\rho+P_{\rm ext}",
    "capacity": r"C=\max\!\left(1,10^{-4}\sum_i n_i c_i\right)",
    "heat": r"T_1=\max\!\left(0,T_0+\frac{10^4 Q}{C}\right)",
    "rate": r"\theta=\frac{T}{T_*},\qquad R=\sum_j \xi_j",
    "suppression": r"f=\frac{\left\lfloor (400-S m)/4\right\rfloor}{100}",
    "consumption": r"\Delta n_i=\sum_j a_{ij}\,\xi_j",
    "release": r"Q=\sum_j q_j\,\xi_j",
    "torque": r"A=120\,b\,m,\qquad v=\frac{r}{1000}",
    "drag": r"L=50+\frac{|v|+1+P_c}{4}",
    "spin": r"r_{t+1}=r_t+A-\mathrm{sgn}(r_t)L",
    "balance": r"|v_*|=4(|A|-50)-1-P_c",
    "mssr": r"M=\left\lfloor\frac{|v|}{2500}\right\rfloor,\quad S_p=\left[\left\lfloor\frac{P}{60000}\right\rfloor-M\right]_+",
    "rigidity": r"S_r=\left[\left\lfloor\frac{10^6-P}{1000}\right\rfloor\right]_+",
    "spin_load": r"S_v=\left\lfloor\frac{|v|}{4000}\right\rfloor+\left[\left\lfloor\frac{|v|}{200}\right\rfloor-800\right]_+",
    "total_load": r"S=S_p+S_v+S_r",
    "shield_gain": r"\Delta H=0.01c-0.03(1-c)",
    "shield_loss": r"\Delta H=-\frac{\lfloor S/50\rfloor}{100}(3-2c)-0.03(1-c)",
    "shield_off": r"\Delta H_{\rm off}=-1",
    "conduct": r"H=\min\{H_{\rm max},K(|v|+69000)(P_c+420)\}",
    "inertia": r"T(t)=T_0+\frac{20\,t\,(I-O)}{10^4}",
    "boil": r"V_{\rm water}=aN,\qquad V_{\rm steam}=bN",
    "secondary": r"O_2=\frac{q\,V}{10}",
    "equilibrium": r"\Delta T=\frac{I-O_1-O_2}{10^4}",
    "ceiling": r"M=O_1+O_2-I",
    "routing": r"A=Q_{\rm core}+Q_{\rm case}",
    "direct": r"G=\lfloor\min(A\,\eta\,k\,c,G_{\rm max},B)\rfloor",
    "pump": r"W=\lceil W_{\rm max}\, f^2\rceil+W_{\rm heat}",
    "net": r"P=G-W,\qquad \eta_{\rm net}=\frac{P}{kQ}",
    "masslaw": r"r=k(T)\prod_i (N_i/N_*)^{p_i}",
    "ratio": r"\xi_{\max}=\min_i(N_i/\nu_i)",
    "shared": r"\sum_j \nu_{Dj}\xi_j\leq N_D",
    "ash": r"N_{i}=N_{i,0}(1-x_{\rm He})",
    "blend": r"N_i=N\,w_i/\sum_j w_j",
    "feedback": r"f=\min(1,\max(0,f_0+Ke/100))",
    "fixedpoint": r"e=T-T_*,\quad \Delta e=(I-O)/10^4",
    "lag": r"f_n=\mathrm{clip}(f_0+Ke_{n-d}/100)",
    "swing": r"A=\max |T-T_*|",
}

def render(name, tex):
    fig = Figure(figsize=(8, 1.5), dpi=160)
    canvas = FigureCanvasAgg(fig)
    label = fig.text(.5,.5, "$"+tex+"$", ha="center", va="center",
                     math_fontfamily="stix", fontsize=56, color="#d6fff8")
    bounds = label.get_window_extent(canvas.get_renderer())
    label.set_fontsize(56 * min(1, 1190 / bounds.width, 206 / bounds.height))
    fig.savefig(OUT / (name+".png"), transparent=True)

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for key, expression in FORMULAS.items():
        render(key, expression)
