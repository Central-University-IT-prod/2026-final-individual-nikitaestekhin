import logging
import sys


def setup_logging(level: str = "INFO") -> None:
    logger = logging.getLogger()
    logger.setLevel(getattr(logging, level.upper()))

    handler = logging.StreamHandler(sys.stdout)

    # Формат: [Дата Время] [Уровень] [Имя логгера] Сообщение
    log_format = "%(asctime)s [%(levelname)s] %(name)s: %(message)s"
    date_format = "%Y-%m-%d %H:%M:%S"

    formatter = logging.Formatter(log_format, datefmt=date_format)
    handler.setFormatter(formatter)

    if logger.handlers:
        logger.handlers.clear()

    logger.addHandler(handler)
