"""User service - manages user operations."""

import random
import string
import uuid
from typing import Optional

from src.domain.models.user import User, UserRole
from src.domain.ports.http_client import HttpClientPort


def random_email() -> str:
    """Generate random email address."""
    random_str = "".join(random.choices(string.ascii_lowercase + string.digits, k=10))
    return f"test_{random_str}@example.com"


def random_username() -> str:
    """Generate random username."""
    random_str = "".join(random.choices(string.ascii_lowercase + string.digits, k=10))
    return f"user_{random_str}"


def random_uuid_friendly_form() -> str:
    """Generate friendly UUID form."""
    return str(uuid.uuid4())[:8]


class UserService:
    """Service for user management operations."""

    def __init__(self, http_client: HttpClientPort, password: str = "tester123"):
        """Initialize user service.

        Args:
            http_client: HTTP client adapter.
            password: Default password for created users.
        """
        self._http_client = http_client
        self._password = password
        self._token_cache: dict[str, str] = {}

    def create_user(
        self,
        email: Optional[str] = None,
        username: Optional[str] = None,
        roles: Optional[list[UserRole]] = None,
        password: Optional[str] = None,
    ) -> User:
        """Create a new user.

        Args:
            email: User email (generated if not provided).
            username: User username (generated if not provided).
            roles: User roles.
            password: User password (uses default if not provided).

        Returns:
            Created User object.
        """
        email = email or random_email()
        username = username or random_username()
        roles = roles or []
        password = password or self._password

        role_strings = [
            role.value if isinstance(role, UserRole) else role for role in roles
        ]

        response = self._http_client.create_user(
            email=email,
            username=username,
            password=password,
            roles=role_strings,
        )

        user = User(
            id=response["id"],
            email=response["email"],
            username=response["username"],
            roles=[UserRole(r) for r in response.get("roles", [])],
        )

        # Cache token for this user
        self._token_cache[user.email] = self._http_client.login(email, password)

        return user

    def get_token(self, email: str, password: Optional[str] = None) -> str:
        """Get authentication token for user.

        Args:
            email: User email.
            password: User password (uses cached if not provided).

        Returns:
            Access token string.
        """
        if email in self._token_cache:
            return self._token_cache[email]

        password = password or self._password
        token = self._http_client.login(email, password)
        self._token_cache[email] = token
        return token
