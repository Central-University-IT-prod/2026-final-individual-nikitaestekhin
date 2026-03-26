import logging
from email.mime.multipart import MIMEMultipart
from email.mime.text import MIMEText

import aiosmtplib

from app.channels.base import NotificationChannel, SendResult
from app.config import EmailSettings

logger = logging.getLogger(__name__)


class EmailChannel(NotificationChannel):
    def __init__(self, settings: EmailSettings) -> None:
        self._settings = settings

    async def send(self, address: str, message: str) -> SendResult:
        subject = "A/B Platform Notification"
        body = message

        if message.startswith("Subject:"):
            lines = message.split("\n", 1)
            subject = lines[0].replace("Subject:", "").strip()
            body = lines[1] if len(lines) > 1 else ""

        msg = MIMEMultipart("alternative")
        msg["Subject"] = subject
        msg["From"] = (
            f"{self._settings.smtp_from_name} <{self._settings.smtp_from_email}>"
        )
        msg["To"] = address

        part = MIMEText(body, "plain", _charset="utf-8")
        msg.attach(part)

        try:
            await aiosmtplib.send(
                msg,
                hostname=self._settings.smtp_host,
                port=self._settings.smtp_port,
                username=self._settings.smtp_user,
                password=self._settings.smtp_password,
                start_tls=self._settings.smtp_use_tls,
                sender=self._settings.smtp_from_email,
                recipients=[address],
            )
            logger.info(f"Email sent to {address}")
            return SendResult(success=True, message_id=address)

        except Exception as e:
            logger.error(f"Email send failed: {e}")
            return SendResult(success=False, error=str(e))

    def get_type(self) -> str:
        return "email"
