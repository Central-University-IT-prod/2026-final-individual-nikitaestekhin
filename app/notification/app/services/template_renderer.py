from typing import Any

from jinja2 import Template

from app.core.events import NotificationEvent
from app.db.repositories import NotificationRule

DEFAULT_TEMPLATE = """
🔔 {{ event_type | replace('_', ' ') | title }}

Эксперимент: {{ experiment_name }}
Фича: {{ feature_key }}
Статус: {{ status }}
{% if completion_decision %}
Решение: {{ completion_decision }}
{% endif %}{% if completion_comment %}
Комментарий: {{ completion_comment }}
{% endif %}
ID: {{ version_id }}
""".strip()


class TemplateRenderer:
    def render(self, rule: NotificationRule, event: NotificationEvent) -> str:
        template_str = rule.message_template
        if template_str is None:
            template_str = DEFAULT_TEMPLATE

        try:
            template = Template(template_str)
            return template.render(**self._get_template_context(event))
        except Exception as e:
            # Fallback to default template on error
            template = Template(DEFAULT_TEMPLATE)
            return template.render(**self._get_template_context(event))

    def _get_template_context(self, event: NotificationEvent) -> dict[str, Any]:
        exp_version = event.experiment_version
        ctx = event.context or {}

        feature_key = None
        if hasattr(ctx, "featureKey") and ctx.featureKey:
            feature_key = ctx.featureKey

        experiment_name = None
        if hasattr(ctx, "experimentName") and ctx.experimentName:
            experiment_name = ctx.experimentName

        return {
            "event_type": event.event_type,
            "timestamp": event.timestamp,
            # Version data
            "version_id": str(exp_version.id),
            "version_number": exp_version.versionNumber,
            "status": exp_version.status,
            # Context data (with fallbacks)
            "feature_id": (
                str(ctx.featureId)
                if hasattr(ctx, "featureId") and ctx.featureId
                else None
            ),
            "feature_key": feature_key,
            "experiment_id": str(exp_version.experimentId),
            "experiment_name": experiment_name,
            "review_group_id": (
                str(ctx.reviewGroup)
                if hasattr(ctx, "reviewGroup") and ctx.reviewGroup
                else (
                    str(exp_version.reviewGroupId)
                    if exp_version.reviewGroupId
                    else None
                )
            ),
            "owner_id": (
                str(ctx.owner_id) if hasattr(ctx, "owner_id") and ctx.owner_id else None
            ),
            "owner_name": ctx.owner_name if hasattr(ctx, "owner_name") else None,
            # Completion data
            "completion_decision": exp_version.completionDecision,
            "completion_comment": exp_version.completionComment,
            "winner_variant_id": (
                str(exp_version.winnerVariantId)
                if exp_version.winnerVariantId
                else None
            ),
        }
