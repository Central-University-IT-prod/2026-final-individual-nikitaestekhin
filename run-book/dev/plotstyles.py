"""
Copied from https://github.com/NikshetSteh/pyplotstyles
I am is author of this repository
"""


from dataclasses import dataclass
from typing import Any

import seaborn as sns
from matplotlib import pyplot as plt

Color = str | tuple[int, int, int]


@dataclass()
class Theme:
    background: Color
    text: Color
    container: Color
    grid: Color

    @property
    def plt_style(self) -> dict[str, Any]:
        return {
            "axes.facecolor": self.background,
            "figure.facecolor": self.background,
            "axes.edgecolor": self.text,
            "axes.labelcolor": self.text,
            "xtick.color": self.text,
            "ytick.color": self.text,
            "text.color": self.text,
            "grid.color": self.grid,
            "grid.linestyle": "--",
            "axes.grid": True,
            "legend.edgecolor": self.text,
            "legend.facecolor": self.background,
            "savefig.facecolor": self.background,
            "savefig.edgecolor": self.background,
            "boxplot.flierprops.markerfacecolor": self.text,
        }


DARK_THEME = Theme(
    background="#1e1f22",
    text="#FFFFFF",
    container="#3C3E44",
    grid="#808080",
)
DARK_COLAB_THEME = Theme(
    background="#383838",
    text="#FFFFFF",
    container="#3C3E44",
    grid="#808080",
)
LIGHT_THEME = Theme(
    background="#FFFFFF",
    text="#000000",
    container="#eeeeee",
    grid="#808080",
)

THEMES = {
    "DARK": DARK_THEME,
    "DARK_COLAB": DARK_COLAB_THEME,
    "LIGHT": LIGHT_THEME,
}


def setup_styles(theme: str | Theme = "DARK") -> None:
    """
    Apply styles and theme
    """
    if isinstance(theme, str):
        theme = THEMES[theme]

    sns.set_theme(style="whitegrid", palette="bright")
    plt.rcParams.update(theme.plt_style)