from app.channels.base import NotificationChannel
from app.channels.email import EmailChannel
from app.channels.telegram import TelegramChannel
from app.config import EmailSettings, TelegramSettings


class ChannelFactory:
    def __init__(
        self,
        telegram_settings: TelegramSettings,
        email_settings: EmailSettings,
    ) -> None:
        self._telegram_channel = TelegramChannel(telegram_settings)
        self._email_channel = EmailChannel(email_settings)

    def get_channel(self, channel_type: str) -> NotificationChannel:
        if channel_type == "TELEGRAM":
            return self._telegram_channel
        elif channel_type == "EMAIL":
            return self._email_channel
        else:
            raise ValueError(f"Unknown channel type: {channel_type}")

    async def close(self) -> None:
        await self._telegram_channel.close()
