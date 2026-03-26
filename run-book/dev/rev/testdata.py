"""
Тестовые данные и фикстуры для тестирования Decide Service
"""
import uuid
import random
from typing import Dict, List, Any
from dataclasses import dataclass


@dataclass
class TestUser:
    """Тестовый пользователь с атрибутами"""
    id: str
    attributes: Dict[str, str]

    @classmethod
    def generate(cls, prefix: str = "user", **extra_attrs) -> "TestUser":
        """Сгенерировать тестового пользователя"""
        user_id = f"{prefix}_{uuid.uuid4().hex[:8]}"
        base_attrs = {
            "age": random.randint(18, 65),
            "platform": random.choice(["ios", "android", "web"]),
            "country": random.choice(["RU", "KZ", "BY", "US"]),
            "app_version": f"{random.randint(1, 3)}.{random.randint(0, 9)}.{random.randint(0, 9)}",
        }
        base_attrs.update(extra_attrs)
        return cls(id=user_id, attributes=base_attrs)


@dataclass
class TestExperiment:
    """Конфигурация тестового эксперимента"""
    feature_key: str
    name: str
    audience_percentage: int
    variants: List[Dict[str, Any]]
    targeting_dsl: str
    default_value: str
    feature_type_metadata: dict

    @classmethod
    def simple_ab_test(cls, feature_key: str) -> "TestExperiment":
        """Создать простой A/B тест без таргетинга"""
        return cls(
            feature_key=feature_key,
            name=f"Simple A/B Test {feature_key}",
            audience_percentage=100,
            variants=[
                {"name": "control", "value": "green", "weight": 50, "isControl": True},
                {"name": "variant_b", "value": "blue", "weight": 50, "isControl": False},
            ],
            targeting_dsl="",
            default_value="green",
            feature_type_metadata={}
        )

    @classmethod
    def targeted_test(cls, feature_key: str, targeting_dsl: str) -> "TestExperiment":
        """Создать A/B тест с таргетингом"""
        return cls(
            feature_key=feature_key,
            name=f"Targeted Test {feature_key}",
            audience_percentage=50,
            variants=[
                {"name": "control", "value": "default", "weight": 60, "isControl": True},
                {"name": "variant_b", "value": "experimental", "weight": 40, "isControl": False},
            ],
            targeting_dsl=targeting_dsl,
            default_value="default",
            feature_type_metadata={},
        )


# ============================================================================
# Тестовые сценарии
# ============================================================================

SCENARIO_NO_EXPERIMENT = {
    "name": "No Active Experiment",
    "description": "Проверка возврата default значения при отсутствии эксперимента",
    "feature_key": f"test_no_exp_{uuid.uuid4().hex[:8]}",
    "default_value": "default_green",
    "expected_value": "default_green",
    "expected_experiment_id": "00000000-0000-0000-0000-000000000000",
    "expected_variant_id": "00000000-0000-0000-0000-000000000000",
}

SCENARIO_NOT_MATCHED_TARGETING = {
    "name": "Targeting Not Matched",
    "description": "Пользователь не проходит таргетинг → default значение",
    "feature_key": f"test_targeting_{uuid.uuid4().hex[:8]}",
    "default_value": "default_value",
    "targeting_dsl": 'g.country == "RU" AND g.age >= 21',
    "user_attributes": {"country": "US", "age": 25},  # Не проходит по стране
    "expected_value": "default_value",
}

SCENARIO_MATCHED_TARGETING = {
    "name": "Targeting Matched",
    "description": "Пользователь проходит таргетинг → variant значение",
    "feature_key": f"test_matched_{uuid.uuid4().hex[:8]}",
    "default_value": "default_value",
    "targeting_dsl": 'g.country == "RU" AND g.age >= 18',
    "user_attributes": {"country": "RU", "age": 25},  # Проходит
    "expected_variant_values": ["control_variant", "test_variant"],
}

SCENARIO_STICKINESS = {
    "name": "Stickiness Check",
    "description": "Один пользователь должен получать один и тот же вариант",
    "feature_key": f"test_sticky_{uuid.uuid4().hex[:8]}",
    "num_requests": 100,
    "variants": ["A", "B", "C"],
}

SCENARIO_DETERMINISM = {
    "name": "Determinism & Distribution",
    "description": "Распределение должно соответствовать весам вариантов",
    "feature_key": f"test_distrib_{uuid.uuid4().hex[:8]}",
    "num_users": 10000,
    "variants": [
        {"name": "control", "weight": 50},
        {"name": "variant_b", "weight": 30},
        {"name": "variant_c", "weight": 20},
    ],
    "tolerance_percent": 5,  # Допустимое отклонение
}

SCENARIO_AUDIENCE_PERCENTAGE = {
    "name": "Audience Percentage",
    "description": "Только X% пользователей должны попасть в эксперимент",
    "feature_key": f"test_audience_{uuid.uuid4().hex[:8]}",
    "audience_percentage": 20,
    "num_users": 1000,
    "tolerance_percent": 5,
}