import logging

import aiohttp

from app.channels.base import NotificationChannel, SendResult
from app.config import TelegramSettings

logger = logging.getLogger(__name__)


class TelegramChannel(NotificationChannel):
    def __init__(self, settings: TelegramSettings) -> None:
        self._settings = settings
        self._session: aiohttp.ClientSession | None = None

    async def _get_session(self) -> aiohttp.ClientSession:
        if self._session is None or self._session.closed:
            self._session = aiohttp.ClientSession()
        return self._session

    async def send(self, address: str, message: str) -> SendResult:
        url = f"{self._settings.telegram_api_url}/bot{self._settings.telegram_bot_token}/sendMessage"

        try:
            session = await self._get_session()
            async with session.post(
                url,
                json={
                    "chat_id": address,
                    "text": message,
                    "parse_mode": "HTML",
                },
            ) as response:
                data = await response.json()
                if response.status == 200 and data.get("ok"):
                    message_id = str(data.get("result", {}).get("message_id", ""))
                    logger.info(f"Telegram message sent to {address}, id: {message_id}")
                    return SendResult(success=True, message_id=message_id)
                else:
                    error = data.get("description", "Unknown error")
                    logger.error(f"Telegram send failed: {error}")
                    return SendResult(success=False, error=error)
        except Exception as e:
            logger.error(f"Telegram send exception: {e}")
            return SendResult(success=False, error=str(e))

    def get_type(self) -> str:
        return "telegram"

    async def close(self) -> None:
        if self._session and not self._session.closed:
            await self._session.close()
