import base64
import io
from typing import Any

import matplotlib.pyplot as plt
import numpy as np
import pandas as pd
from matplotlib.figure import Figure


class ChartGenerator:
    def __init__(self, width: int = 1200, height: int = 600, dpi: int = 100):
        self.width = width
        self.height = height
        self.dpi = dpi

    def _encode_to_base64(self, fig: Figure) -> str:
        buffer = io.BytesIO()
        fig.savefig(buffer, format="png", bbox_inches="tight")
        buffer.seek(0)
        image_bytes = buffer.getvalue()
        encoded = base64.b64encode(image_bytes).decode("utf-8")
        plt.close(fig)
        return encoded

    def generate_line_chart(
        self,
        data: list[dict[str, Any]],
        x_key: str,
        y_key: str,
        hue_key: str,
        title: str,
        x_label: str,
        y_label: str,
    ) -> str:
        fig, ax = plt.subplots(figsize=(self.width / self.dpi, self.height / self.dpi), dpi=self.dpi)
        
        df = pd.DataFrame(data)
        
        if df.empty:
            ax.text(0.5, 0.5, "No data available", ha="center", va="center", transform=ax.transAxes)
            ax.set_title(title)
            ax.set_xlabel(x_label)
            ax.set_ylabel(y_label)
            return self._encode_to_base64(fig)
        
        grouped = df.groupby(hue_key)
        
        for name, group in grouped:
            sorted_group = group.sort_values(x_key)
            ax.plot(sorted_group[x_key], sorted_group[y_key], marker="o", label=str(name))
        
        ax.legend(loc="best")
        ax.set_title(title)
        ax.set_xlabel(x_label)
        ax.set_ylabel(y_label)
        
        plt.setp(ax.xaxis.get_majorticklabels(), rotation=45, ha="right")
        
        fig.tight_layout()
        return self._encode_to_base64(fig)

    def generate_bar_chart(
        self,
        data: list[dict[str, Any]],
        x_key: str,
        y_key: str,
        title: str,
        x_label: str,
        y_label: str,
    ) -> str:
        fig, ax = plt.subplots(figsize=(self.width / self.dpi, self.height / self.dpi), dpi=self.dpi)
        
        df = pd.DataFrame(data)
        
        if df.empty:
            ax.text(0.5, 0.5, "No data available", ha="center", va="center", transform=ax.transAxes)
            ax.set_title(title)
            ax.set_xlabel(x_label)
            ax.set_ylabel(y_label)
            return self._encode_to_base64(fig)
        
        x_values = df[x_key].astype(str).tolist()
        y_values = df[y_key].tolist()
        
        x_pos = np.arange(len(x_values))
        ax.bar(x_pos, y_values)
        
        ax.set_xticks(x_pos)
        ax.set_xticklabels(x_values, rotation=45, ha="right")
        ax.set_title(title)
        ax.set_xlabel(x_label)
        ax.set_ylabel(y_label)
        
        fig.tight_layout()
        return self._encode_to_base64(fig)

    def generate_stacked_bar_timeseries(
        self,
        data: list[dict[str, Any]],
        date_key: str,
        success_key: str,
        error_key: str,
        title: str,
        x_label: str,
        y_label: str,
    ) -> str:
        fig, ax = plt.subplots(figsize=(self.width / self.dpi, self.height / self.dpi), dpi=self.dpi)
        
        df = pd.DataFrame(data)
        
        if df.empty:
            ax.text(0.5, 0.5, "No data available", ha="center", va="center", transform=ax.transAxes)
            ax.set_title(title)
            ax.set_xlabel(x_label)
            ax.set_ylabel(y_label)
            return self._encode_to_base64(fig)
        
        x_values = df[date_key].astype(str).tolist()
        success_values = df[success_key].tolist()
        error_values = df[error_key].tolist()
        
        x_pos = np.arange(len(x_values))
        
        ax.bar(x_pos, success_values, label="Valid")
        ax.bar(x_pos, error_values, bottom=success_values, label="Invalid")
        
        ax.set_xticks(x_pos)
        ax.set_xticklabels(x_values, rotation=45, ha="right")
        ax.legend(loc="best")
        ax.set_title(title)
        ax.set_xlabel(x_label)
        ax.set_ylabel(y_label)
        
        fig.tight_layout()
        return self._encode_to_base64(fig)

    def generate_pie_chart(
        self,
        data: list[dict[str, Any]],
        label_key: str,
        value_key: str,
        title: str,
    ) -> str:
        fig, ax = plt.subplots(figsize=(self.width / self.dpi, self.height / self.dpi), dpi=self.dpi)
        
        df = pd.DataFrame(data)
        
        if df.empty:
            ax.text(0.5, 0.5, "No data available", ha="center", va="center", transform=ax.transAxes)
            ax.set_title(title)
            return self._encode_to_base64(fig)
        
        labels = df[label_key].fillna("Unknown").astype(str).tolist()
        values = df[value_key].tolist()
        
        filtered = [(l, v) for l, v in zip(labels, values) if v > 0]
        if not filtered:
            ax.text(0.5, 0.5, "No data available", ha="center", va="center", transform=ax.transAxes)
            ax.set_title(title)
            return self._encode_to_base64(fig)
        
        labels, values = zip(*filtered)
        
        ax.pie(values, labels=labels, autopct="%1.1f%%", startangle=90)
        ax.axis("equal")
        ax.set_title(title)
        
        fig.tight_layout()
        return self._encode_to_base64(fig)
