class NotificationServiceError(Exception):
    pass


class DatabaseError(NotificationServiceError):
    pass


class RedisError(NotificationServiceError):
    pass


class RabbitMQError(NotificationServiceError):
    pass


class ChannelError(NotificationServiceError):
    pass


class TemplateError(NotificationServiceError):
    pass
