import json
import time
from datetime import datetime, timezone
from typing import Literal
from uuid import uuid4

import grpc
import requests as r

from config import *
from proto.events_pb2 import CreateEventRequest, CreateEventResponse
from proto.events_pb2_grpc import EventIngestionServiceStub
from proto.features_pb2 import FeatureValueRequest, FeatureValueResponse
from proto.features_pb2_grpc import DecideServiceStub

events_service = EventIngestionServiceStub(grpc.insecure_channel(EVENT_SERVICE))
features_service = DecideServiceStub(grpc.insecure_channel(FEATURE_SERVICE))


def response_to_error_message(response: r.Response) -> str:
    return f"{response.url} ({response.status_code}): {response.text}"


def get_user_token(login: str = DEFAULT_ADMIN_EMAIL, password: str = DEFAULT_ADMIN_PASSWORD) -> str:
    res = r.post(
        BASE_URL + "/auth/login",
        json={"email": login, "password": password},
    )
    assert res.status_code == 200, response_to_error_message(res)
    return res.json()["accessToken"]


def auth_helper(token_override: str | None = None) -> dict:
    return {
        "Authorization": f"Bearer {token_override or get_user_token()}",
    }


def create_user(
        email: str,
        username: str,
        password: str,
        roles: list[str],
        auth: str | None = None
) -> dict:
    res = r.post(
        BASE_URL + "/users",
        json={
            "email": email,
            "username": username,
            "password": password,
            "roles": roles
        },
        headers=auth_helper(auth)
    )
    assert res.status_code == 201, response_to_error_message(res)
    return res.json()


def create_metric(
        metric_key: str,
        description: str,
        dsl_expression: str,
        auth: str | None = None
) -> dict:
    res = r.post(
        BASE_URL + "/metrics",
        headers=auth_helper(auth),
        json={
            "metricKey": metric_key,
            "description": description,
            "dslExpression": dsl_expression
        }
    )
    assert res.status_code == 201, response_to_error_message(res)
    return res.json()


def create_event(
        event_key: str,
        name: str,
        description: str,
        validation_scheme: dict,
        auth: str | None = None
) -> dict:
    res = r.post(
        BASE_URL + "/events",
        json={
            "eventKey": event_key,
            "name": name,
            "description": description,
            "validationSchema": validation_scheme,
        },
        headers=auth_helper(auth),
    )
    assert res.status_code == 201, response_to_error_message(res)
    return res.json()


def create_feature(
        feature_key: str,
        default_value: str,
        description: str = "Default description",
        feature_type: str = "STRING",
        feature_type_meta: dict | None = None,
        auth: str | None = None
) -> dict:
    if feature_type_meta is None:
        feature_type_meta = {}
    res = r.post(
        BASE_URL + "/features",
        json={
            "featureKey": feature_key,
            "featureType": feature_type,
            "defaultValue": default_value,
            "description": description,
            "featureTypeMetadata": feature_type_meta
        },
        headers=auth_helper(auth),
    )

    assert res.status_code == 201, response_to_error_message(res)
    return res.json()


def get_feature(feature_key: str, user: dict) -> FeatureValueResponse:
    request = FeatureValueRequest(
        feature_key=feature_key,
        subject_id=user["sub_id"],
        subject_attributes=json.dumps(user["request_data"]),
    )

    res = features_service.GetFeatureValue(request)
    return res


def create_experiment(
        feature_key: str,
        name: str,
        audience_percentage: int,
        variants: list[dict],
        targeting_dsl: str = "",
        auth: str | None = None,
        metrics: list[str] | None = None,
        guardrail: str = "",
        guardrail_check_frequency_sec: int | None = None
) -> dict:
    if metrics is None:
        metrics = []
    res = r.post(
        BASE_URL + "/experiments",
        json={
            "featureKey": feature_key,
            "name": name,
            "audiencePercentage": audience_percentage,
            "variants": variants,
            "targetingDslRaw": targeting_dsl,
            "guardrailDslRaw": guardrail,
            "metricIds": metrics,
            "durationSeconds": 60 * 60,
            "guardrailCheckFrequencySec": guardrail_check_frequency_sec
        },
        headers=auth_helper(auth)
    )
    assert res.status_code == 201, f"Create experiment failed: {res.text}"
    return res.json()


def create_reviewer_group(
        name: str,
        quorum_size: int = 1,
        description: str = "Approve group",
        auth: str | None = None
) -> dict:
    res = r.post(
        BASE_URL + "/review-groups",
        json={
            "name": name,
            "quorumSize": quorum_size,
            "description": description
        },
        headers=auth_helper(auth)
    )
    assert res.status_code == 201, response_to_error_message(res)
    return res.json()


def add_reviewer_to_reviewer_group(
        reviewer_id: str,
        reviewer_group_id: str,
        auth: str | None = None
) -> dict:
    res = r.post(
        BASE_URL + f"/review-groups/{reviewer_group_id}/reviewers",
        json={
            "userId": reviewer_id
        },
        headers=auth_helper(auth)
    )
    assert res.status_code == 201, response_to_error_message(res)
    return res.json()


def add_experimenter_to_reviewer_group(
        experimenter_id: str,
        reviewer_group_id: str,
        auth: str | None = None
) -> dict:
    res = r.post(
        BASE_URL + f"/review-groups/{reviewer_group_id}/experimenters",
        json={
            "userId": experimenter_id
        },
        headers=auth_helper(auth)
    )
    assert res.status_code == 201, response_to_error_message(res)
    return res.json()


def get_current_version(
        experiment_id: str,
        auth: str | None = None
) -> dict:
    res = r.get(
        BASE_URL + "/experiments/" + experiment_id + "/current-version",
        headers=auth_helper(auth)
    )
    assert res.status_code == 200
    return res.json()


def submit_for_review(experiment_id: str, version_number: int, auth: str | None = None) -> dict:
    res = r.post(
        BASE_URL + f"/experiments/{experiment_id}/versions/{version_number}/submit-review",
        headers=auth_helper(auth)
    )
    assert res.status_code == 200, response_to_error_message(res)
    return res.json()


def submit_review_decision(
        experiment_id: str,
        version_number: int,
        decision: str,
        comment: str = "",
        auth: str | None = None
) -> dict:
    res = r.post(
        BASE_URL + f"/experiments/{experiment_id}/versions/{version_number}/review",
        json={"decision": decision, "comment": comment},
        headers=auth_helper(auth)
    )
    assert res.status_code == 204, f"Review decision failed: {res.text}"
    return {}


def start_experiment(experiment_id: str, auth: str | None = None) -> dict:
    res = r.post(
        BASE_URL + f"/experiments/{experiment_id}/start",
        headers=auth_helper(auth)
    )
    assert res.status_code == 200, f"Start experiment failed: {res.text}"
    return res.json()


def send_event(event: CreateEventRequest) -> CreateEventResponse:
    response = events_service.CreateEvent(event)
    assert response.success, response
    return response


def get_experiment_by_id(
        experiment_id: str,
        auth: str | None = None
) -> dict:
    res = r.get(
        BASE_URL + f"/experiments/{experiment_id}",
        headers=auth_helper(auth)
    )
    assert res.status_code == 200, response_to_error_message(res)
    return res.json()


def get_experiment_versions(
        experiment_id: str,
        auth: str | None = None
) -> list:
    res = r.get(
        BASE_URL + f"/experiments/{experiment_id}/versions",
        headers=auth_helper(auth)
    )
    assert res.status_code == 200, response_to_error_message(res)
    return res.json()


def try_start_experiment_without_assert(
        experiment_id: str,
        auth: str | None = None
) -> r.Response:
    res = r.post(
        BASE_URL + f"/experiments/{experiment_id}/start",
        headers=auth_helper(auth)
    )
    return res


def try_submit_review_decision_without_assert(
        experiment_id: str,
        version_number: int,
        decision: str,
        comment: str = "",
        auth: str | None = None
) -> r.Response:
    res = r.post(
        BASE_URL + f"/experiments/{experiment_id}/versions/{version_number}/review",
        json={"decision": decision, "comment": comment},
        headers=auth_helper(auth)
    )
    return res


def get_review_group_by_id(
        group_id: str,
        auth: str | None = None
) -> dict:
    res = r.get(
        BASE_URL + f"/review-groups/{group_id}",
        headers=auth_helper(auth)
    )
    assert res.status_code == 200, response_to_error_message(res)
    return res.json()


def try_invalid_status_transition(
        experiment_id: str,
        version_number: int,
        transition_type: str,
        auth: str | None = None
) -> r.Response:
    res = r.post(
        BASE_URL + f"/experiments/{experiment_id}/{transition_type}",
        headers=auth_helper(auth)
    )
    return res


def complete_experiment(
        experiment_id: str,
        auth: str | None = None
) -> dict:
    res = r.post(
        BASE_URL + f"/experiments/{experiment_id}/complete",
        headers=auth_helper(auth),
        json={}
    )
    assert res.status_code == 200, response_to_error_message(res)
    return res.json()


def random_uuid_friendly_form() -> str:
    return str(uuid4()).replace("-", "_")


def random_email() -> str:
    return f"{random_uuid_friendly_form()}@email.com"


def random_username() -> str:
    return f"{random_uuid_friendly_form()} username"


def send_event_raw(
        event_type: str,
        subject_id: str,
        session_id: str,
        event_id: str,
        props: dict,
        created_at_unix_ms: int | None = None,
        variant_id: str | None = None,
        experiment_id: str | None = None,
) -> CreateEventResponse:
    """Отправляет событие с произвольными параметрами для тестов валидации."""
    if created_at_unix_ms is None:
        created_at_unix_ms = int(time.time() * 1000)

    request = CreateEventRequest(
        event_type=event_type,
        created_at_unix_ms=created_at_unix_ms,
        session_id=session_id,
        subject_id=subject_id,
        event_id=event_id,
        props=json.dumps(props),
    )
    if variant_id:
        request.variant_id = variant_id
    if experiment_id:
        request.experiment_id = experiment_id

    return events_service.CreateEvent(request)


def try_send_event_without_assert(
        event_type: str,
        subject_id: str,
        session_id: str,
        event_id: str,
        props: dict,
        created_at_unix_ms: int | None = None,
        variant_id: str | None = None,
        experiment_id: str | None = None,
) -> tuple[bool, str]:
    """Пытается отправить событие, возвращает (успех, сообщение об ошибке)."""
    try:
        response = send_event_raw(
            event_type=event_type,
            subject_id=subject_id,
            session_id=session_id,
            event_id=event_id,
            props=props,
            created_at_unix_ms=created_at_unix_ms,
            variant_id=variant_id,
            experiment_id=experiment_id,
        )
        return response.success, "" if response.success else response.error
    except grpc.RpcError as e:
        return False, str(e)


def get_experiment_metrics(
        experiment_id: str,
        start_ts: int,
        end_ts: int,
        auth: str | None = None
) -> dict:
    """Получает агрегированные метрики эксперимента за временное окно."""
    res = r.get(
        BASE_URL + f"/experiments/{experiment_id}/metrics",
        params={"startTs": start_ts, "endTs": end_ts},
        headers=auth_helper(auth)
    )
    assert res.status_code == 200, response_to_error_message(res)
    return res.json()


def get_feature_with_decision_id(feature_key: str, user: dict) -> tuple[FeatureValueResponse, str]:
    """Получает значение флага и возвращает decision_id для атрибуции."""
    request = FeatureValueRequest(
        feature_key=feature_key,
        subject_id=user["sub_id"],
        subject_attributes=json.dumps(user["request_data"]),
    )
    res = features_service.GetFeatureValue(request)
    # decision_id обычно в metadata или как отдельное поле
    decision_id = getattr(res, "decision_id", None) or getattr(res, "request_id", None)
    return res, decision_id


def get_plot(
        experiment_id: str,
        version_number: int,
        start_time: datetime | float,
        end_time: datetime | float,
        bucket_unit: str,
        bucket_value: int,
        auth: str | None = None
) -> dict:
    if not isinstance(start_time, datetime):
        start_time = datetime.fromtimestamp(start_time, tz=timezone.utc)
    if not isinstance(end_time, datetime):
        end_time = datetime.fromtimestamp(end_time, tz=timezone.utc)

    res = r.post(
        BASE_URL + f"/experiments/{experiment_id}/versions/{version_number}/metrics/timeseries",
        json={
            "startTime": start_time.isoformat(),
            "endTime": end_time.isoformat(),
            "bucketUnit": bucket_unit,
            "bucketValue": bucket_value,
        },
        headers=auth_helper(auth)
    )
    assert res.status_code == 200, response_to_error_message(res)
    return res.json()


def archive_experiment(
        experiment_id: str,
        decision: Literal["ROLLOUT", "ROLLBACK", "NO_EFFECT"],
        comment: str,
        winner_variant: str | None = None,
        auth: str | None = None
) -> dict:
    res = r.post(
        BASE_URL + f"/experiments/{experiment_id}/archive",
        json={
            "decision": decision,
            "winnerVariantId": winner_variant,
            "comment": comment,
        },
        headers=auth_helper(auth)
    )
    assert res.status_code == 200, response_to_error_message(res)
    return res.json()


def create_channel(
        address: str,
        channel_type: Literal["TELEGRAM", "EMAIL"],
        name: str = "Sample Channel",
        auth: str | None = None
) -> dict:
    res = r.post(
        BASE_URL + "/notifications/channels",
        json={
            "type": channel_type,
            "address": address,
            "name": name,
        },
        headers=auth_helper(auth)
    )
    assert res.status_code == 201, response_to_error_message(res)
    return res.json()


def create_notification_rule(
        name: str,
        event_type: str | None = None,
        channel_id: list[str] | None = None,
        severity: Literal["INFO", "WARNING", "CRITICAL"] | None = None,
        feature_id: str | None = None,
        review_group_id: str | None = None,
        message_template: str | None = None,
        rate_limit: int | None = None,
        rate_limit_window: int | None = None,
        auth: str | None = None,
) -> dict:
    res = r.post(
        BASE_URL + "/notifications/rules",
        json={
            "name": name,
            "eventType": event_type,
            "channelIds": channel_id,
            "severity": severity,
            "featureId": feature_id,
            "reviewGroupId": review_group_id,
            "messageTemplate": message_template,
            "rateLimit": rate_limit,
            "rateLimitWindowSec": rate_limit_window,
        },
        headers=auth_helper(auth)
    )

    assert res.status_code == 201, response_to_error_message(res)
    return res.json()


def ready():
    res = r.get(BASE_URL + "/ready")
    assert res.status_code == 200, response_to_error_message(res)


def health():
    res = r.get(BASE_URL + "/health")
    assert res.status_code == 200, response_to_error_message(res)


def get_nginx_metrics() -> str:
    res = r.get(BASE_URL.removesuffix("/api/v1") + "/metrics")
    assert res.status_code == 200, response_to_error_message(res)
    return res.text


def get_business_metrics() -> str:
    res = r.get(BASE_URL + "/metrics-export")
    assert res.status_code == 200, response_to_error_message(res)
    return res.text
