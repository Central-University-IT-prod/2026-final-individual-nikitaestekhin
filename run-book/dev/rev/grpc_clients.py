"""
gRPC клиенты для всех сервисов платформы
"""
import grpc
from typing import Optional, Dict, Any, List
from proto.features_pb2_grpc import DecideServiceStub
from proto.features_pb2 import (
    FeatureValueRequest,
    FeatureValueResponse,
    FeatureValuesRequest,
    FeatureValuesResponse,
    FeatureFlagRequest,
)


class DecideServiceClient:
    """Клиент для Decide Service (gRPC)"""

    def __init__(self, address: str = "localhost:50051"):
        self.channel = grpc.insecure_channel(address)
        self.stub = DecideServiceStub(self.channel)

    def get_feature_value(
            self,
            feature_key: str,
            subject_id: str,
            subject_attributes: Dict[str, str],
            default_value: str = "",
    ) -> FeatureValueResponse:
        """
        Получить значение флага для субъекта

        Args:
            feature_key: Ключ флага
            subject_id: Идентификатор субъекта (user_id/device_id)
            subject_attributes: Атрибуты для таргетинга (JSON строка)
            default_value: Значение по умолчанию

        Returns:
            FeatureValueResponse с value, variant_id, experiment_id
        """
        import json

        request = FeatureValueRequest(
            feature_key=feature_key,
            subject_id=subject_id,
            subject_attributes=json.dumps(subject_attributes),
        )

        print(json.dumps(subject_attributes, indent=2))
        response = self.stub.GetFeatureValue(request)
        return response

    def get_feature_values(
            self,
            subject_id: str,
            subject_attributes: Dict[str, str],
            feature_keys: List[str],
            default_values: Optional[Dict[str, str]] = None,
    ) -> FeatureValuesResponse:
        """
        Получить значения нескольких флагов за один запрос

        Args:
            subject_id: Идентификатор субъекта
            subject_attributes: Атрибуты для таргетинга
            feature_keys: Список ключей флагов
            default_values: Дефолтные значения для каждого флага

        Returns:
            FeatureValuesResponse с map feature_key -> FeatureValueResponse
        """
        import json

        default_values = default_values or {}

        features = [
            FeatureFlagRequest(
                feature_key=key,
            )
            for key in feature_keys
        ]

        request = FeatureValuesRequest(
            subject_id=subject_id,
            subject_attributes=json.dumps(subject_attributes),
            features=features,
        )

        response = self.stub.GetFeatureValues(request)
        return response

    def close(self):
        """Закрыть gRPC канал"""
        self.channel.close()