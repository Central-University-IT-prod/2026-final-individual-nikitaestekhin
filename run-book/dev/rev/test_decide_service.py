"""
Тесты для Decide Service (gRPC)
Покрывает требования ТЗ раздел 3: Runtime Decide
"""
import time
import uuid
import random
import string
from collections import Counter
from dataclasses import dataclass
from typing import Dict, List, Any, Optional

import requests

from grpc_clients import DecideServiceClient
from testdata import (
    TestUser,
    SCENARIO_NO_EXPERIMENT,
    SCENARIO_NOT_MATCHED_TARGETING,
    SCENARIO_MATCHED_TARGETING,
    SCENARIO_STICKINESS,
    SCENARIO_DETERMINISM,
    SCENARIO_AUDIENCE_PERCENTAGE,
)

# ============================================================================
# CONFIG
# ============================================================================

DECIDE_SERVICE_ADDR = "localhost:50054"
ADMIN_API_BASE_URL = "http://localhost:8080"
ADMIN_EMAIL = "tester@test.com"
ADMIN_PASSWORD = "tester123"

NULL_UUID = "00000000-0000-0000-0000-000000000000"

# Shared approvers (can be in multiple groups)
SEED_FIELD = "".join(random.choices(string.ascii_letters + string.digits, k=10))
APPROVER_1_USERNAME = "test_approver_1_" + SEED_FIELD
APPROVER_1_PASSWORD = "password123"
APPROVER_1_EMAIL = f"approver1@lotty.ru_{SEED_FIELD}"

APPROVER_2_USERNAME = "test_approver_2_" + SEED_FIELD
APPROVER_2_PASSWORD = "password123"
APPROVER_2_EMAIL = f"approver2@lotty.ru_{SEED_FIELD}"

# Global storage
USER_TOKENS = {}
USER_IDS = {}


# ============================================================================
# AUTH & USER MANAGEMENT HELPERS
# ============================================================================

def get_token(email: str, password: str) -> str:
    """Получить access token"""
    res = requests.post(
        f"{ADMIN_API_BASE_URL}/api/v1/auth/login",
        json={"email": email, "password": password},
    )
    if res.status_code != 200:
        raise Exception(f"Login failed for {email}: {res.text}")
    return res.json()["accessToken"]


def get_admin_token() -> str:
    return get_token(ADMIN_EMAIL, ADMIN_PASSWORD)


def create_user(username: str, email: str, password: str, roles: List[str]) -> str:
    """
    Создает пользователя через Admin API и возвращает его ID.
    """
    admin_token = get_admin_token()
    headers = {"Authorization": f"Bearer {admin_token}"}

    payload = {
        "username": username,
        "email": email,
        "password": password,
        "roles": roles,
        "isActive": True
    }

    res = requests.post(f"{ADMIN_API_BASE_URL}/api/v1/users", json=payload, headers=headers)

    if res.status_code == 201:
        user_id = res.json()["id"]
        print(f"✅ Created user: {username} (ID: {user_id})")
        return user_id
    elif res.status_code == 409:
        # User exists, fetch ID
        list_res = requests.get(
            f"{ADMIN_API_BASE_URL}/api/v1/users?username={username}",
            headers=headers
        )
        if list_res.status_code == 200 and len(list_res.json()["content"]) > 0:
            user_id = list_res.json()["content"][0]["id"]
            print(f"⚠️ Found existing user: {username} (ID: {user_id})")
            return user_id
        else:
            raise Exception(f"User {username} exists but could not be retrieved.")
    else:
        raise Exception(f"Failed to create user {username}: {res.status_code} {res.text}")


def setup_shared_approvers() -> Dict[str, str]:
    """
    Creates shared approver users (once, at startup).
    Approvers can be in multiple groups, so they can be shared across tests.
    """
    print("\n🔧 Setting up shared approvers...")

    app1_id = create_user(
        APPROVER_1_USERNAME, APPROVER_1_EMAIL, APPROVER_1_PASSWORD, ["APPROVER"]
    )

    app2_id = create_user(
        APPROVER_2_USERNAME, APPROVER_2_EMAIL, APPROVER_2_PASSWORD, ["APPROVER"]
    )

    # Get tokens
    USER_TOKENS["admin"] = get_admin_token()
    USER_TOKENS["APPROVER_1"] = get_token(APPROVER_1_EMAIL, APPROVER_1_PASSWORD)
    USER_TOKENS["APPROVER_2"] = get_token(APPROVER_2_EMAIL, APPROVER_2_PASSWORD)

    USER_IDS["APPROVER_1"] = app1_id
    USER_IDS["APPROVER_2"] = app2_id

    print("✅ Shared approvers setup complete.")
    print(f"   APPROVER 1 ID: {app1_id}")
    print(f"   APPROVER 2 ID: {app2_id}")

    return {
        "approver_1_id": app1_id,
        "approver_2_id": app2_id
    }


def create_review_group(name: str, quorum_size: int = 2) -> dict:
    """Создать группу ревью"""
    admin_token = get_admin_token()
    res = requests.post(
        f"{ADMIN_API_BASE_URL}/api/v1/review-groups",
        headers={"Authorization": f"Bearer {admin_token}"},
        json={"name": name, "quorumSize": quorum_size, "description": f"Group {name}"},
    )
    if res.status_code == 409:
        # Find existing
        res = requests.get(
            f"{ADMIN_API_BASE_URL}/api/v1/review-groups",
            headers={"Authorization": f"Bearer {admin_token}"}
        )
        groups = [g for g in res.json() if g['name'] == name]
        if groups:
            return groups[0]

    assert res.status_code == 201, f"Create review group failed: {res.text}"
    return res.json()


def add_experimenter_to_group(group_id: str, experimenter_id: str) -> dict:
    """Добавить экспериментатора в группу"""
    admin_token = get_admin_token()
    res = requests.post(
        f"{ADMIN_API_BASE_URL}/api/v1/review-groups/{group_id}/experimenters",
        headers={"Authorization": f"Bearer {admin_token}"},
        json={"userId": experimenter_id},
    )
    if res.status_code == 409:
        return {"status": "already_exists"}
    assert res.status_code == 201, f"Add experimenter failed: {res.text}"
    return res.json()


def add_reviewer_to_group(group_id: str, reviewer_id: str) -> dict:
    """Добавить аппрувера в группу"""
    admin_token = get_admin_token()
    res = requests.post(
        f"{ADMIN_API_BASE_URL}/api/v1/review-groups/{group_id}/reviewers",
        headers={"Authorization": f"Bearer {admin_token}"},
        json={"userId": reviewer_id},
    )
    if res.status_code == 409:
        return {"status": "already_exists"}
    assert res.status_code == 201, f"Add reviewer failed: {res.text}"
    return res.json()


def create_test_experimenter(test_name: str) -> Dict[str, Any]:
    """
    Creates a NEW experimenter + review group for a specific test.
    This ensures test isolation (ТЗ 0.3: one experimenter = one group).

    Returns:
        Dictionary with experimenter_id, experimenter_token, group_id
    """
    # Unique names per test to avoid conflicts
    unique_suffix = str(uuid.uuid4())[:8]
    experimenter_username = f"test_exp_{test_name}_{unique_suffix}"
    experimenter_email = f"exp.{test_name}.{unique_suffix}@lotty.ru"
    experimenter_password = "password123"

    # Create experimenter user
    experimenter_id = create_user(
        experimenter_username,
        experimenter_email,
        experimenter_password,
        ["EXPERIMENTER"]
    )

    # Get experimenter token
    experimenter_token = get_token(experimenter_email, experimenter_password)

    # Create dedicated review group for this test
    group_name = f"TestGroup_{test_name}_{unique_suffix}"
    group = create_review_group(group_name, quorum_size=2)

    # Add experimenter to their dedicated group
    add_experimenter_to_group(group["id"], experimenter_id)

    # Add shared approvers to this group
    add_reviewer_to_group(group["id"], USER_IDS["APPROVER_1"])
    add_reviewer_to_group(group["id"], USER_IDS["APPROVER_2"])

    print(f"✅ Created isolated test context: experimenter={experimenter_id}, group={group['id']}")

    return {
        "experimenter_id": experimenter_id,
        "experimenter_token": experimenter_token,
        "group_id": group["id"]
    }


# ============================================================================
# FEATURE FLAGS & TAGS (Prerequisites)
# ============================================================================

def create_feature(feature_key: str, default_value: str, feature_type: str = "STRING") -> dict:
    """Создать feature flag через Admin API"""
    token = get_admin_token()
    res = requests.post(
        f"{ADMIN_API_BASE_URL}/api/v1/features",
        headers={"Authorization": f"Bearer {token}"},
        json={
            "featureKey": feature_key,
            "featureType": feature_type,
            "defaultValue": default_value,
            "description": f"Test feature {feature_key}",
            "featureTypeMetadata": {}
        },
    )

    if res.status_code == 409:
        # Feature exists, get it
        res = requests.get(
            f"{ADMIN_API_BASE_URL}/api/v1/features/key/{feature_key}",
            headers={"Authorization": f"Bearer {token}"},
        )
        return res.json()

    assert res.status_code == 201, f"Create feature failed: {res.text}"
    return res.json()


# ============================================================================
# EXPERIMENTS
# ============================================================================

def create_experiment(
        feature_key: str,
        name: str,
        audience_percentage: int,
        variants: List[Dict],
        targeting_dsl: str = "",
        token_override: Optional[str] = None,
) -> dict:
    """Создать эксперимент через Admin API"""
    token = token_override or USER_TOKENS["EXPERIMENTER"]
    res = requests.post(
        f"{ADMIN_API_BASE_URL}/api/v1/experiments",
        headers={"Authorization": f"Bearer {token}"},
        json={
            "featureKey": feature_key,
            "name": name,
            "audiencePercentage": audience_percentage,
            "variants": variants,
            "targetingDslRaw": targeting_dsl,
            "guardrailDslRaw": "",
            "metricIds": []
        },
    )
    assert res.status_code == 201, f"Create experiment failed: {res.text}"
    return res.json()


def get_current_version(experiment_id: str, token: str) -> dict:
    """Получить текущую версию эксперимента"""
    res = requests.get(
        f"{ADMIN_API_BASE_URL}/api/v1/experiments/{experiment_id}/current-version",
        headers={"Authorization": f"Bearer {token}"},
    )
    assert res.status_code == 200, f"{res.status_code} {res.text}"
    return res.json()


def submit_for_review(experiment_id: str, version_number: int, token: str) -> dict:
    """Отправить эксперимент на ревью"""
    res = requests.post(
        f"{ADMIN_API_BASE_URL}/api/v1/experiments/{experiment_id}/versions/{version_number}/submit-review",
        headers={"Authorization": f"Bearer {token}"},
    )
    assert res.status_code == 200, f"Submit for review failed: {res.text}"
    return res.json()


def submit_review_decision(
        experiment_id: str,
        version_number: int,
        decision: str,
        comment: str = "",
        token: Optional[str] = None
):
    """Отправить решение ревьюера"""
    token = token or USER_TOKENS["APPROVER_1"]
    res = requests.post(
        f"{ADMIN_API_BASE_URL}/api/v1/experiments/{experiment_id}/versions/{version_number}/review",
        headers={"Authorization": f"Bearer {token}"},
        json={"decision": decision, "comment": comment},
    )
    assert res.status_code == 204, f"Review decision failed: {res.text}"
    print(res.text)
    return {}


def start_experiment(experiment_id: str, token: str) -> dict:
    """Запустить эксперимент"""
    res = requests.post(
        f"{ADMIN_API_BASE_URL}/api/v1/experiments/{experiment_id}/start",
        headers={"Authorization": f"Bearer {token}"},
    )
    assert res.status_code == 200, f"Start experiment failed: {res.text}"
    return res.json()


def submit_and_approve_experiment(
        experiment_id: str,
        experimenter_token: str,
        approver_tokens: Optional[List[str]] = None
) -> dict:
    """
    Отправить эксперимент на ревью и получить одобрение от аппруверов.

    Args:
        experiment_id: ID эксперимента
        experimenter_token: Токен экспериментатора
        approver_tokens: Список токенов аппруверов (минимум 1)

    Returns:
        Статус эксперимента после запуска
    """
    approver_tokens = approver_tokens or [USER_TOKENS["APPROVER_1"]]

    # Get version
    version = get_current_version(experiment_id, experimenter_token)
    version_number = version["versionNumber"]

    # Submit for review (EXPERIMENTER submits)
    submit_for_review(experiment_id, version_number, experimenter_token)
    print("   📤 Submitted for review")

    # Get approvals from approvers (APPROVERS approve)
    for i, approver_token in enumerate(approver_tokens):
        submit_review_decision(
            experiment_id,
            version_number,
            "APPROVE",
            f"Auto-approved by approver {i + 1} for test",
            token=approver_token
        )
        print(f"   ✅ Approver {i + 1} voted APPROVE")

    # Verify status changed to APPROVED
    v_final = get_current_version(experiment_id, experimenter_token)
    print(f"   📋 Current status: {v_final['status']}")

    # Start experiment (EXPERIMENTER starts)
    started = start_experiment(experiment_id, experimenter_token)
    assert started["status"] == "RUNNING"
    print("   🚀 Experiment STARTED successfully")

    return started


# ============================================================================
# TEST HELPERS
# ============================================================================

@dataclass
class TestResult:
    """Результат теста"""
    name: str
    passed: bool
    message: str
    details: Dict[str, Any]


def assert_close_to_expected(
        actual: float,
        expected: float,
        tolerance_percent: float,
        msg: str = "",
) -> bool:
    """Проверить, что значение в допустимых пределах"""
    if expected == 0:
        return actual == 0

    deviation = abs(actual - expected) / expected * 100
    passed = deviation <= tolerance_percent

    if not passed:
        print(f"   ⚠️ {msg}: expected {expected:.2f}%, got {actual:.2f}% (deviation: {deviation:.2f}%)")

    return passed


# ============================================================================
# TEST SCENARIOS
# ============================================================================

class DecideServiceTests:
    """Набор тестов для Decide Service"""

    def __init__(self):
        self.client = DecideServiceClient(DECIDE_SERVICE_ADDR)
        self.test_results: List[TestResult] = []
        self.test_contexts: Dict[str, Dict] = {}

    def cleanup(self):
        """Очистка ресурсов"""
        self.client.close()

    def record_result(self, result: TestResult):
        """Записать результат теста"""
        self.test_results.append(result)
        status = "✅ PASS" if result.passed else "❌ FAIL"
        print(f"\n{status} | {result.name}")
        print(f"   {result.message}")
        if result.details:
            for key, value in result.details.items():
                print(f"   • {key}: {value}")

    # -------------------------------------------------------------------------
    # Тест 1: Отсутствие эксперимента → default значение
    # -------------------------------------------------------------------------

    def test_no_active_experiment(self) -> TestResult:
        """
        ТЗ 3.3: Если нет активного эксперимента → возвращается default значение
        """
        scenario = SCENARIO_NO_EXPERIMENT

        try:
            # Feature создан, но эксперимента нет
            create_feature(scenario["feature_key"], scenario["default_value"])

            # Запрос к Decide Service
            response = self.client.get_feature_value(
                feature_key=scenario["feature_key"],
                subject_id="test_user_001",
                subject_attributes={},
                default_value=scenario["default_value"],
            )

            # Проверки
            checks = {
                "value_matches_default": response.value == scenario["expected_value"],
                "experiment_id_is_null": response.experiment_id == scenario["expected_experiment_id"],
                "variant_id_is_null": response.variant_id == scenario["expected_variant_id"],
            }

            passed = all(checks.values())

            return TestResult(
                name=scenario["name"],
                passed=passed,
                message="Default value returned correctly" if passed else "Default value check failed",
                details={
                    "response.value": response.value,
                    "response.experiment_id": response.experiment_id,
                    "response.variant_id": response.variant_id,
                    "checks": checks,
                },
            )

        except Exception as e:
            return TestResult(
                name=scenario["name"],
                passed=False,
                message=f"Exception: {str(e)}",
                details={},
            )

    # -------------------------------------------------------------------------
    # Тест 2: Эксперимент есть, но таргетинг не прошёл → default
    # -------------------------------------------------------------------------

    def test_targeting_not_matched(self) -> TestResult:
        """
        ТЗ 3.3: Если эксперимент есть, но пользователь не проходит таргетинг → default
        """
        scenario = SCENARIO_NOT_MATCHED_TARGETING

        try:
            # Setup: создать экспериментатора и группу
            test_context = create_test_experimenter("targeting_no_match")
            self.test_contexts["targeting_no_match"] = test_context

            # Feature
            create_feature(scenario["feature_key"], scenario["default_value"])

            # Experiment
            experiment = create_experiment(
                feature_key=scenario["feature_key"],
                name=scenario["name"],
                audience_percentage=100,
                variants=[
                    {"name": "control", "value": "control_variant", "weight": 50},
                    {"name": "test", "value": "test_variant", "weight": 50},
                ],
                targeting_dsl=scenario["targeting_dsl"],
                token_override=test_context["experimenter_token"]
            )

            # Submit & Approve
            submit_and_approve_experiment(
                experiment["id"],
                test_context["experimenter_token"],
                [USER_TOKENS["APPROVER_1"], USER_TOKENS["APPROVER_2"]]
            )

            # Wait for cache sync
            time.sleep(1)

            # Запрос с атрибутами, которые НЕ проходят таргетинг
            response = self.client.get_feature_value(
                feature_key=scenario["feature_key"],
                subject_id="test_user_no_match",
                subject_attributes=scenario["user_attributes"],
                default_value=scenario["default_value"],
            )

            passed = (
                    response.value == scenario["expected_value"] and
                    response.experiment_id == NULL_UUID
            )

            return TestResult(
                name=scenario["name"],
                passed=passed,
                message="User correctly excluded by targeting" if passed else "Targeting exclusion failed",
                details={
                    "response.value": response.value,
                    "expected.value": scenario["expected_value"],
                    "targeting_dsl": scenario["targeting_dsl"],
                    "user_attributes": scenario["user_attributes"],
                },
            )

        except Exception as e:
            raise e
            return TestResult(
                name=scenario["name"],
                passed=False,
                message=f"Exception: {str(e)}",
                details={},
            )

    # -------------------------------------------------------------------------
    # Тест 3: Эксперимент + таргетинг прошёл → variant значение
    # -------------------------------------------------------------------------

    def test_targeting_matched(self) -> TestResult:
        """
        ТЗ 3.3: Если эксперимент применился → возвращается значение варианта
        """
        scenario = SCENARIO_MATCHED_TARGETING

        try:
            # Setup: создать экспериментатора и группу
            test_context = create_test_experimenter("targeting_matched")
            self.test_contexts["targeting_matched"] = test_context

            # Feature
            create_feature(scenario["feature_key"], scenario["default_value"])

            # Experiment
            experiment = create_experiment(
                feature_key=scenario["feature_key"],
                name=scenario["name"],
                audience_percentage=100,
                variants=[
                    {"name": "control", "value": "control_variant", "weight": 50},
                    {"name": "test", "value": "test_variant", "weight": 50},
                ],
                targeting_dsl=scenario["targeting_dsl"],
                token_override=test_context["experimenter_token"]
            )

            # Submit & Approve
            submit_and_approve_experiment(
                experiment["id"],
                test_context["experimenter_token"],
                [USER_TOKENS["APPROVER_1"], USER_TOKENS["APPROVER_2"]]
            )

            time.sleep(1)

            # Запрос с атрибутами, которые ПРОХОДЯТ таргетинг
            response = self.client.get_feature_value(
                feature_key=scenario["feature_key"],
                subject_id="test_user_matched",
                subject_attributes=scenario["user_attributes"],
                default_value=scenario["default_value"],
            )

            passed = (
                    response.value in scenario["expected_variant_values"] and
                    response.experiment_id != NULL_UUID and
                    response.variant_id != NULL_UUID
            )

            return TestResult(
                name=scenario["name"],
                passed=passed,
                message="User correctly matched to experiment" if passed else "Experiment matching failed",
                details={
                    "response.value": response.value,
                    "response.experiment_id": response.experiment_id,
                    "response.variant_id": response.variant_id,
                    "expected_variant_values": scenario["expected_variant_values"],
                },
            )

        except Exception as e:
            return TestResult(
                name=scenario["name"],
                passed=False,
                message=f"Exception: {str(e)}",
                details={},
            )

    # -------------------------------------------------------------------------
    # Тест 4: Stickiness — один пользователь = один вариант
    # -------------------------------------------------------------------------

    def test_stickiness(self) -> TestResult:
        """
        ТЗ 3.5.2: Один субъект не должен "прыгать" между вариантами
        """
        scenario = SCENARIO_STICKINESS

        try:
            # Setup: создать экспериментатора и группу
            test_context = create_test_experimenter("stickiness")
            self.test_contexts["stickiness"] = test_context

            # Feature
            create_feature(scenario["feature_key"], "default")

            variants = [
                {"name": v, "value": f"value_{v}", "weight": 33}
                for v in scenario["variants"]
            ]
            variants[0]["weight"] = 34  # Balance weights

            # Experiment
            experiment = create_experiment(
                feature_key=scenario["feature_key"],
                name=scenario["name"],
                audience_percentage=100,
                variants=variants,
                targeting_dsl="",
                token_override=test_context["experimenter_token"]
            )

            # Submit & Approve
            submit_and_approve_experiment(
                experiment["id"],
                test_context["experimenter_token"],
                [USER_TOKENS["APPROVER_1"], USER_TOKENS["APPROVER_2"]]
            )

            time.sleep(1)

            # 100 запросов от одного пользователя
            user_id = f"sticky_user_{uuid.uuid4().hex[:8]}"
            responses = []

            for i in range(scenario["num_requests"]):
                response = self.client.get_feature_value(
                    feature_key=scenario["feature_key"],
                    subject_id=user_id,
                    subject_attributes={"test_run": str(i)},
                    default_value="default",
                )
                responses.append(response)

            # Проверка: все variant_id должны быть одинаковыми
            variant_ids = [r.variant_id for r in responses]
            unique_variants = set(variant_ids)

            passed = len(unique_variants) == 1 and variant_ids[0] != NULL_UUID

            return TestResult(
                name=scenario["name"],
                passed=passed,
                message=f"Stickiness verified: {len(unique_variants)} unique variant(s)" if passed else "Stickiness failed - user got multiple variants",
                details={
                    "num_requests": len(responses),
                    "unique_variants": len(unique_variants),
                    "variant_ids": list(unique_variants),
                    "first_value": responses[0].value,
                    "last_value": responses[-1].value,
                },
            )

        except Exception as e:
            return TestResult(
                name=scenario["name"],
                passed=False,
                message=f"Exception: {str(e)}",
                details={},
            )

    # -------------------------------------------------------------------------
    # Тест 5: Детерминизм и распределение по весам
    # -------------------------------------------------------------------------

    def test_determinism_and_distribution(self) -> TestResult:
        """
        ТЗ 3.5.1: Детерминизм + распределение должно соответствовать весам
        """
        scenario = SCENARIO_DETERMINISM

        try:
            # Setup: создать экспериментатора и группу
            test_context = create_test_experimenter("distribution")
            self.test_contexts["distribution"] = test_context

            # Feature
            create_feature(scenario["feature_key"], "default")

            variants = [
                {"name": v["name"], "value": f"value_{v['name']}", "weight": v["weight"]}
                for v in scenario["variants"]
            ]

            # Experiment
            experiment = create_experiment(
                feature_key=scenario["feature_key"],
                name=scenario["name"],
                audience_percentage=100,
                variants=variants,
                targeting_dsl="",
                token_override=test_context["experimenter_token"]
            )

            # Submit & Approve
            submit_and_approve_experiment(
                experiment["id"],
                test_context["experimenter_token"],
                [USER_TOKENS["APPROVER_1"], USER_TOKENS["APPROVER_2"]]
            )

            time.sleep(1)

            # 10000 разных пользователей
            variant_counter = Counter()

            for i in range(scenario["num_users"]):
                user = TestUser.generate(prefix="dist_user", idx=str(i))

                response = self.client.get_feature_value(
                    feature_key=scenario["feature_key"],
                    subject_id=user.id,
                    subject_attributes=user.attributes,
                    default_value="default",
                )

                variant_counter[response.value] += 1

            # Проверка распределения
            total = sum(variant_counter.values())
            expected_weights = {f"value_{v['name']}": v["weight"] for v in scenario["variants"]}

            distribution_ok = True
            actual_distribution = {}

            for variant_name, expected_weight in expected_weights.items():
                actual_count = variant_counter.get(variant_name, 0)
                actual_percent = (actual_count / total) * 100
                actual_distribution[variant_name] = f"{actual_percent:.2f}%"

                if not assert_close_to_expected(
                        actual_percent,
                        expected_weight,
                        scenario["tolerance_percent"],
                        f"Variant {variant_name}"
                ):
                    distribution_ok = False

            passed = distribution_ok and total == scenario["num_users"]

            return TestResult(
                name=scenario["name"],
                passed=passed,
                message=f"Distribution verified across {total} users" if passed else "Distribution outside tolerance",
                details={
                    "total_users": total,
                    "expected_weights": expected_weights,
                    "actual_distribution": actual_distribution,
                    "tolerance_percent": scenario["tolerance_percent"],
                },
            )

        except Exception as e:
            return TestResult(
                name=scenario["name"],
                passed=False,
                message=f"Exception: {str(e)}",
                details={},
            )

    # -------------------------------------------------------------------------
    # Тест 6: Audience Percentage — только X% попадают в эксперимент
    # -------------------------------------------------------------------------

    def test_audience_percentage(self) -> TestResult:
        """
        ТЗ 2.2: Доля аудитории эксперимента
        """
        scenario = SCENARIO_AUDIENCE_PERCENTAGE

        try:
            # Setup: создать экспериментатора и группу
            test_context = create_test_experimenter("audience")
            self.test_contexts["audience"] = test_context

            # Feature
            create_feature(scenario["feature_key"], "default")

            # Experiment
            experiment = create_experiment(
                feature_key=scenario["feature_key"],
                name=scenario["name"],
                audience_percentage=scenario["audience_percentage"],
                variants=[
                    {"name": "test", "value": "experiment_value", "weight": 100},
                ],
                targeting_dsl="",
                token_override=test_context["experimenter_token"]
            )

            # Submit & Approve
            submit_and_approve_experiment(
                experiment["id"],
                test_context["experimenter_token"],
                [USER_TOKENS["APPROVER_1"], USER_TOKENS["APPROVER_2"]]
            )

            time.sleep(1)

            # 1000 пользователей
            in_experiment = 0
            total = scenario["num_users"]

            for i in range(total):
                user_id = f"audience_user_{i}"

                response = self.client.get_feature_value(
                    feature_key=scenario["feature_key"],
                    subject_id=user_id,
                    subject_attributes={},
                    default_value="default",
                )

                if response.experiment_id != NULL_UUID:
                    in_experiment += 1

            actual_percent = (in_experiment / total) * 100
            expected_percent = scenario["audience_percentage"]

            passed = assert_close_to_expected(
                actual_percent,
                expected_percent,
                scenario["tolerance_percent"],
                "Audience percentage"
            )

            return TestResult(
                name=scenario["name"],
                passed=passed,
                message=f"{in_experiment}/{total} users in experiment ({actual_percent:.2f}%)",
                details={
                    "total_users": total,
                    "users_in_experiment": in_experiment,
                    "actual_percent": f"{actual_percent:.2f}%",
                    "expected_percent": f"{expected_percent}%",
                    "tolerance_percent": scenario["tolerance_percent"],
                },
            )

        except Exception as e:
            return TestResult(
                name=scenario["name"],
                passed=False,
                message=f"Exception: {str(e)}",
                details={},
            )

    # -------------------------------------------------------------------------
    # Тест 7: Batch запрос (GetFeatureValues)
    # -------------------------------------------------------------------------

    def test_batch_request(self) -> TestResult:
        """
        ТЗ 3.2: Batch запрос для нескольких флагов
        """
        try:
            feature_keys = []

            # Создать 3 флага
            for i in range(3):
                key = f"batch_test_flag_{i}_{uuid.uuid4().hex[:6]}"
                create_feature(key, f"default_{i}")
                feature_keys.append(key)

            # Batch запрос
            response = self.client.get_feature_values(
                subject_id="batch_user_001",
                subject_attributes={},
                feature_keys=feature_keys,
            )

            # Проверка: все флаги в ответе
            passed = len(response.feature_values) == len(feature_keys)

            for key in feature_keys:
                if key not in response.feature_values:
                    passed = False
                    break

            return TestResult(
                name="Batch Request (GetFeatureValues)",
                passed=passed,
                message=f"Batch request returned {len(response.feature_values)}/{len(feature_keys)} flags",
                details={
                    "requested_flags": len(feature_keys),
                    "returned_flags": len(response.feature_values),
                },
            )

        except Exception as e:
            return TestResult(
                name="Batch Request (GetFeatureValues)",
                passed=False,
                message=f"Exception: {str(e)}",
                details={},
            )

    # -------------------------------------------------------------------------
    # Тест 8: Determinism — повторный запрос = тот же результат
    # -------------------------------------------------------------------------

    def test_determinism_same_user(self) -> TestResult:
        """
        ТЗ 3.5.1: Одинаковый запрос → одинаковый результат
        """
        try:
            # Setup: создать экспериментатора и группу
            test_context = create_test_experimenter("determinism")
            self.test_contexts["determinism"] = test_context

            feature_key = f"determinism_test_{uuid.uuid4().hex[:8]}"
            create_feature(feature_key, "default")

            # Experiment
            experiment = create_experiment(
                feature_key=feature_key,
                name="Determinism Test",
                audience_percentage=100,
                variants=[
                    {"name": "A", "value": "value_A", "weight": 50},
                    {"name": "B", "value": "value_B", "weight": 50},
                ],
                targeting_dsl="",
                token_override=test_context["experimenter_token"]
            )

            # Submit & Approve
            submit_and_approve_experiment(
                experiment["id"],
                test_context["experimenter_token"],
                [USER_TOKENS["APPROVER_1"], USER_TOKENS["APPROVER_2"]]
            )

            time.sleep(1)

            user_id = f"determinism_user_{uuid.uuid4().hex[:8]}"
            attributes = {"platform": "ios", "country": "RU"}

            # 2 запроса
            response1 = self.client.get_feature_value(
                feature_key=feature_key,
                subject_id=user_id,
                subject_attributes=attributes,
                default_value="default",
            )

            response2 = self.client.get_feature_value(
                feature_key=feature_key,
                subject_id=user_id,
                subject_attributes=attributes,
                default_value="default",
            )

            passed = (
                    response1.value == response2.value and
                    response1.variant_id == response2.variant_id and
                    response1.experiment_id == response2.experiment_id
            )

            return TestResult(
                name="Determinism (Same User, Same Request)",
                passed=passed,
                message="Determinism verified" if passed else "Determinism failed",
                details={
                    "response1.value": response1.value,
                    "response2.value": response2.value,
                    "response1.variant_id": response1.variant_id,
                    "response2.variant_id": response2.variant_id,
                },
            )

        except Exception as e:
            return TestResult(
                name="Determinism (Same User, Same Request)",
                passed=False,
                message=f"Exception: {str(e)}",
                details={},
            )

    # -------------------------------------------------------------------------
    # Запуск всех тестов
    # -------------------------------------------------------------------------

    def run_all_tests(self):
        """Запустить все тесты"""
        print("\n" + "=" * 80)
        print("LOTTY A/B PLATFORM - DECIDE SERVICE TEST SUITE")
        print("=" * 80)
        print(f"\n📍 Decide Service: {DECIDE_SERVICE_ADDR}")
        print(f"📍 Admin API: {ADMIN_API_BASE_URL}")
        print("=" * 80)

        # 1. Setup shared approvers (once)
        setup_shared_approvers()

        tests = [
            self.test_no_active_experiment,
            self.test_targeting_not_matched,
            self.test_targeting_matched,
            self.test_stickiness,
            self.test_determinism_and_distribution,
            self.test_audience_percentage,
            self.test_batch_request,
            self.test_determinism_same_user,
        ]

        for test_func in tests:
                result = test_func()
                self.record_result(result)

        # Summary
        self.print_summary()

        return all(r.passed for r in self.test_results)

    def print_summary(self):
        """Вывести сводку по тестам"""
        print("\n" + "=" * 80)
        print("TEST SUMMARY")
        print("=" * 80)

        passed = sum(1 for r in self.test_results if r.passed)
        failed = sum(1 for r in self.test_results if not r.passed)
        total = len(self.test_results)

        print(f"\n📊 Total: {total} | ✅ Passed: {passed} | ❌ Failed: {failed}")
        print("\nDetailed Results:")
        print("-" * 80)

        for result in self.test_results:
            status = "✅ PASS" if result.passed else "❌ FAIL"
            print(f"{status} | {result.name}")

        print("-" * 80)

        if failed == 0:
            print("\n🎉 ALL TESTS PASSED!")
        else:
            print(f"\n⚠️  {failed} test(s) failed. Check details above.")

        print("=" * 80)


# ============================================================================
# MAIN
# ============================================================================

if __name__ == "__main__":
    import sys

    tests = DecideServiceTests()

    try:
        success = tests.run_all_tests()
        sys.exit(0 if success else 1)
    finally:
        tests.cleanup()