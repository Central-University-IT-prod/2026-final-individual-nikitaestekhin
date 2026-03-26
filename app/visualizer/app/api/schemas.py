from datetime import datetime, date
from typing import Optional
from uuid import UUID

from pydantic import BaseModel, Field



class TimeseriesChartRequest(BaseModel):
    experiment_id: UUID
    version_number: int
    metric_id: UUID
    start_time: datetime
    end_time: datetime


class MetricsSummaryRequest(BaseModel):
    experiment_id: UUID
    version_id: UUID
    metric_id: UUID



class TimeseriesDataPoint(BaseModel):
    timestamp: str
    value: float
    variant_name: str


class MetricsSummaryDataPoint(BaseModel):
    variant_name: str
    metric_value: float


class EventsValidationData(BaseModel):
    success_count: int
    error_count: int


class EventsTimeseriesDataPoint(BaseModel):
    date: str
    success_count: int
    error_count: int


class UserDistributionDataPoint(BaseModel):
    variant_name: Optional[str]
    user_count: int



class ChartResponse(BaseModel):
    chart_type: str
    image_base64: str
    data: list
