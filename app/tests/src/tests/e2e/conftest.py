"""E2E test fixtures."""

import pytest

from src.adapters.config import get_settings
from src.adapters.grpc import GrpcClientAdapter
from src.adapters.http import HttpClientAdapter
from src.domain.services.event_service import EventService
from src.domain.services.experiment_service import ExperimentService
from src.domain.services.feature_service import FeatureService
from src.domain.services.metric_service import MetricService
from src.domain.services.user_service import UserService


@pytest.fixture(scope="session")
def settings():
    """Get application settings."""
    return get_settings()


@pytest.fixture(scope="session")
def admin_token(settings):
    """Login as default admin and get token."""
    client = HttpClientAdapter(
        base_url=settings.api_base_url,
        timeout=settings.api_timeout,
    )
    try:
        token = client.login(settings.admin_email, settings.admin_password)
        return token
    finally:
        client.close()


@pytest.fixture(scope="session")
def test_admin_user(settings, admin_token):
    """Create a test admin user for all tests.

    This user is used for operations that require admin privileges,
    so we don't modify the default admin account.
    """
    client = HttpClientAdapter(
        base_url=settings.api_base_url,
        timeout=settings.api_timeout,
        admin_token=admin_token,
    )
    try:
        # Create a dedicated test admin
        import uuid

        test_email = f"test_admin_{str(uuid.uuid4())[:8]}@test.com"
        test_user = client.create_user(
            email=test_email,
            username=f"test_admin_{str(uuid.uuid4())[:8]}",
            password=settings.test_password,
            roles=["ADMIN"],
        )
        # Login as test admin
        test_token = client.login(test_email, settings.test_password)
        return {"user": test_user, "token": test_token, "email": test_email}
    finally:
        client.close()


@pytest.fixture(scope="function")
def http_client(settings, test_admin_user):
    """Create HTTP client adapter with test admin token."""
    client = HttpClientAdapter(
        base_url=settings.api_base_url,
        timeout=settings.api_timeout,
        admin_token=test_admin_user["token"],
    )
    yield client
    client.close()


@pytest.fixture(scope="function")
def grpc_client(settings):
    """Create gRPC client adapter."""
    client = GrpcClientAdapter(
        target=settings.grpc_target,
        timeout=settings.grpc_timeout,
    )
    yield client
    client.close()


@pytest.fixture(scope="function")
def user_service(http_client, settings):
    """Create user service."""
    return UserService(http_client=http_client, password=settings.test_password)


@pytest.fixture(scope="function")
def feature_service(http_client, grpc_client):
    """Create feature service."""
    return FeatureService(http_client=http_client, grpc_client=grpc_client)


@pytest.fixture(scope="function")
def experiment_service(http_client):
    """Create experiment service."""
    return ExperimentService(http_client=http_client)


@pytest.fixture(scope="function")
def event_service(http_client, grpc_client):
    """Create event service."""
    return EventService(http_client=http_client, grpc_client=grpc_client)


@pytest.fixture(scope="function")
def metric_service(http_client):
    """Create metric service."""
    return MetricService(http_client=http_client)
