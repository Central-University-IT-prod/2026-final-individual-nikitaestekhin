import httpx
from datetime import datetime
from typing import Any


class AdminServiceClient:
    def __init__(self, base_url: str):
        self.base_url = base_url.rstrip("/")

    async def get_timeseries(
        self,
        experiment_id: str,
        version_number: int,
        metric_id: str,
        start_time: datetime,
        end_time: datetime,
        auth_token: str,
    ) -> dict[str, Any]:
        url = f"{self.base_url}/api/v1/experiments/{experiment_id}/versions/{version_number}/metrics/timeseries"
        
        headers = {
            "Authorization": auth_token,
            "Content-Type": "application/json",
        }
        
        payload = {
            "startTime": start_time.isoformat().replace("+00:00", "Z"),
            "endTime": end_time.isoformat().replace("+00:00", "Z"),
            "bucketUnit": "DAY",
            "bucketValue": 1,
        }
        
        async with httpx.AsyncClient() as client:
            response = await client.post(url, headers=headers, json=payload)
            response.raise_for_status()
            return response.json()

    async def get_summary_metrics(
        self,
        experiment_id: str,
        version_id: str,
        metric_id: str,
        auth_token: str,
    ) -> list[dict[str, Any]]:
        url = f"{self.base_url}/api/v1/experiments/{experiment_id}/versions/{version_id}/metrics"
        
        headers = {
            "Authorization": auth_token,
        }
        
        async with httpx.AsyncClient() as client:
            response = await client.get(url, headers=headers)
            response.raise_for_status()
            return response.json()
