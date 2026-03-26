"""Ports - interfaces for external systems."""

from src.domain.ports.grpc_client import GrpcClientPort
from src.domain.ports.http_client import HttpClientPort

__all__ = ["GrpcClientPort", "HttpClientPort"]
