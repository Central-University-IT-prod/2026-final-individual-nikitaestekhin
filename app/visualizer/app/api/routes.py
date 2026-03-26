from typing import Annotated

from fastapi import APIRouter, HTTPException, Query, Request, status

from app.api.schemas import (
    ChartResponse,
    EventsTimeseriesDataPoint,
    EventsValidationData,
    MetricsSummaryDataPoint,
    MetricsSummaryRequest,
    TimeseriesChartRequest,
    TimeseriesDataPoint,
    UserDistributionDataPoint,
)
from app.config import settings
from app.services.admin_client import AdminServiceClient
from app.services.chart_generator import ChartGenerator
from app.services.db_client import DatabaseClient

router = APIRouter(prefix="/api/v1/charts", tags=["charts"])


def _get_auth_token(request: Request) -> str:
    auth_header = request.headers.get("Authorization")
    if not auth_header:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Authorization header is required",
        )
    return auth_header


@router.post("/timeseries", response_model=ChartResponse)
async def get_timeseries_chart(
    request: Request,
    request_body: TimeseriesChartRequest,
):
    auth_token = _get_auth_token(request)

    admin_client = AdminServiceClient(settings.admin_service_url)
    chart_generator = ChartGenerator(
        width=settings.chart_width,
        height=settings.chart_height,
    )

    try:
        admin_response = await admin_client.get_timeseries(
            experiment_id=str(request_body.experiment_id),
            version_number=request_body.version_number,
            metric_id=str(request_body.metric_id),
            start_time=request_body.start_time,
            end_time=request_body.end_time,
            auth_token=auth_token,
        )
    except Exception as e:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail=f"Failed to fetch data from Admin Service: {str(e)}",
        )

    data_points = []
    metrics = admin_response.get("metrics", [])

    for metric in metrics:
        variant_results = metric.get("variantResults", [])
        for variant_result in variant_results:
            variant_name = variant_result.get("variantName", "Unknown")
            points = variant_result.get("points", [])
            for point in points:
                data_points.append(
                    {
                        "timestamp": point.get("timestamp", ""),
                        "value": point.get("value", 0),
                        "variant_name": variant_name,
                    }
                )

    if not data_points:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="No data found for the specified parameters",
        )

    image_base64 = chart_generator.generate_line_chart(
        data=data_points,
        x_key="timestamp",
        y_key="value",
        hue_key="variant_name",
        title=f"Metrics Timeseries\nExperiment: {request_body.experiment_id}",
        x_label="Time",
        y_label="Metric Value",
    )

    response_data = [
        TimeseriesDataPoint(
            timestamp=item["timestamp"],
            value=item["value"],
            variant_name=item["variant_name"],
        ).model_dump()
        for item in data_points
    ]

    return ChartResponse(
        chart_type="line",
        image_base64=image_base64,
        data=response_data,
    )


@router.post("/metrics-summary", response_model=ChartResponse)
async def get_metrics_summary_chart(
    request: Request,
    request_body: MetricsSummaryRequest,
):
    auth_token = _get_auth_token(request)

    admin_client = AdminServiceClient(settings.admin_service_url)
    chart_generator = ChartGenerator(
        width=settings.chart_width,
        height=settings.chart_height,
    )

    try:
        admin_response = await admin_client.get_summary_metrics(
            experiment_id=str(request_body.experiment_id),
            version_id=str(request_body.version_id),
            metric_id=str(request_body.metric_id),
            auth_token=auth_token,
        )
    except Exception as e:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail=f"Failed to fetch data from Admin Service: {str(e)}",
        )

    data_points = []
    for item in admin_response:
        data_points.append(
            {
                "variant_name": item.get("variantName", "Unknown"),
                "metric_value": item.get("metricValue", 0),
            }
        )

    if not data_points:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="No data found for the specified parameters",
        )

    image_base64 = chart_generator.generate_bar_chart(
        data=data_points,
        x_key="variant_name",
        y_key="metric_value",
        title=f"Metrics Summary\nExperiment: {request_body.experiment_id}",
        x_label="Variant",
        y_label="Metric Value",
    )

    response_data = [
        MetricsSummaryDataPoint(
            variant_name=item["variant_name"],
            metric_value=item["metric_value"],
        ).model_dump()
        for item in data_points
    ]

    return ChartResponse(
        chart_type="bar",
        image_base64=image_base64,
        data=response_data,
    )


@router.get("/events-validation", response_model=ChartResponse)
async def get_events_validation_chart(
    request: Request,
    experiment_id: Annotated[str, Query(...)],
    event_type: Annotated[str, Query(...)],
):
    _get_auth_token(request)
    db_client = DatabaseClient(settings.database_url)
    await db_client.connect()
    try:
        success_count, error_count = await db_client.get_event_validation_summary(
            experiment_id=experiment_id,
            event_type=event_type,
        )
    finally:
        await db_client.disconnect()

    data = EventsValidationData(
        success_count=success_count,
        error_count=error_count,
    )

    chart_data = [
        {"variant": "Valid", "count": success_count},
        {"variant": "Invalid", "count": error_count},
    ]

    chart_generator = ChartGenerator(
        width=settings.chart_width,
        height=settings.chart_height,
    )

    image_base64 = chart_generator.generate_bar_chart(
        data=chart_data,
        x_key="variant",
        y_key="count",
        title=f"Events Validation Summary\nExperiment: {experiment_id}, Event Type: {event_type}",
        x_label="Status",
        y_label="Count",
    )

    return ChartResponse(
        chart_type="bar",
        image_base64=image_base64,
        data=[data.model_dump()],
    )


@router.get("/events-timeseries", response_model=ChartResponse)
async def get_events_timeseries_chart(
    request: Request,
    experiment_id: Annotated[str, Query(...)],
    event_type: Annotated[str, Query(...)],
    days: Annotated[int, Query(..., ge=1)],
):
    _get_auth_token(request)

    db_client = DatabaseClient(settings.database_url)
    await db_client.connect()
    try:
        data = await db_client.get_events_timeseries(
            experiment_id=experiment_id,
            event_type=event_type,
            days=days,
        )
    finally:
        await db_client.disconnect()

    chart_generator = ChartGenerator(
        width=settings.chart_width,
        height=settings.chart_height,
    )

    image_base64 = chart_generator.generate_stacked_bar_timeseries(
        data=data,
        date_key="date",
        success_key="success_count",
        error_key="error_count",
        title=f"Events Validation Over Time\nExperiment: {experiment_id}, Event Type: {event_type}",
        x_label="Date",
        y_label="Count",
    )

    response_data = [
        EventsTimeseriesDataPoint(
            date=item["date"],
            success_count=item["success_count"],
            error_count=item["error_count"],
        ).model_dump()
        for item in data
    ]

    return ChartResponse(
        chart_type="line",
        image_base64=image_base64,
        data=response_data,
    )


@router.get("/user-distribution", response_model=ChartResponse)
async def get_user_distribution_chart(
    request: Request,
    experiment_id: Annotated[str, Query(...)],
):
    _get_auth_token(request)

    db_client = DatabaseClient(settings.database_url)
    await db_client.connect()
    try:
        data = await db_client.get_user_distribution(
            experiment_id=experiment_id,
        )
        print(data)
    finally:
        await db_client.disconnect()

    chart_generator = ChartGenerator(
        width=settings.chart_width,
        height=settings.chart_height,
    )

    image_base64 = chart_generator.generate_pie_chart(
        data=data,
        label_key="variant_name",
        value_key="user_count",
        title=f"User Distribution by Variant\nExperiment: {experiment_id}",
    )

    response_data = [
        UserDistributionDataPoint(
            variant_name=item["variant_name"],
            user_count=item["user_count"],
        ).model_dump()
        for item in data
    ]

    return ChartResponse(
        chart_type="pie",
        image_base64=image_base64,
        data=response_data,
    )
