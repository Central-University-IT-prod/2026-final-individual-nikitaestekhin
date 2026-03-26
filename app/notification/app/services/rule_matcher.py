from app.core.events import NotificationEvent
from app.db.repositories import NotificationRule


def get_severity_from_event_type(event_type: str) -> str:
    severity_map: dict[str, str] = {
        "experiment.guardrail_triggered": "CRITICAL",
        "experiment.declined": "WARNING",
        "experiment.paused": "WARNING",
        "experiment.sent_for_review": "INFO",
        "experiment.approved": "INFO",
        "experiment.started": "INFO",
        "experiment.completed": "INFO",
        "experiment.archived": "INFO",
    }
    return severity_map.get(event_type, "INFO")


def match_rules(
    event: NotificationEvent, rules: list[NotificationRule]
) -> list[NotificationRule]:
    matched: list[NotificationRule] = []
    event_severity = get_severity_from_event_type(event.event_type)

    feature_id = None
    if event.context and event.context.featureId:
        feature_id = event.context.featureId

    review_group_id = None
    if event.context and event.context.reviewGroup:
        review_group_id = event.context.reviewGroup
    elif event.experiment_version.reviewGroupId:
        review_group_id = event.experiment_version.reviewGroupId

    for rule in rules:
        if not rule.is_active:
            continue

        if rule.event_type and rule.event_type != event.event_type:
            continue

        rule_severity = event.severity if event.severity else event_severity
        if rule.severity and rule.severity != rule_severity:
            continue

        if rule.feature_id and str(rule.feature_id) != str(feature_id):
            continue

        if rule.review_group_id and str(rule.review_group_id) != str(review_group_id):
            continue

        matched.append(rule)

    return matched
