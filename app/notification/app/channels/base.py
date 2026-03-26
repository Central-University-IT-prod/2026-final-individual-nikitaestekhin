from abc import ABC, abstractmethod
from dataclasses import dataclass
from typing import Optional


@dataclass
class SendResult:
    success: bool
    message_id: Optional[str] = None
    error: Optional[str] = None


class NotificationChannel(ABC):
    @abstractmethod
    async def send(self, address: str, message: str) -> SendResult:
        pass

    @abstractmethod
    def get_type(self) -> str:
        pass
