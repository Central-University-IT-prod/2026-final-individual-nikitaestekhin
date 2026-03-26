# %% [markdown]
# # Prepare
# %%
import uuid
from datetime import timedelta

import pandas as pd
import seaborn as sns
from matplotlib import pyplot as plt

from api import *
from plotstyles import setup_styles
# %%
setup_styles("DARK")
# %% [markdown]
# # Scenarios
# %% [markdown]
# ## Create some elements
# %%
GLOBAL_PASSWORD = "tester123"
# %%
user_experimenter_1 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "EXPERIMENTER",
    ]
)
user_experimenter_2 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "EXPERIMENTER",
    ]
)
# %%
user_reviewer_1 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "APPROVER",
    ]
)
user_reviewer_2 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "APPROVER",
    ]
)
# %%
review_group_1 = create_reviewer_group(
    f"Test review group f{uuid4()}"
)
# %%
add_experimenter_to_reviewer_group(
    experimenter_id=user_experimenter_1["id"],
    reviewer_group_id=review_group_1["id"],
)
# %%
add_reviewer_to_reviewer_group(
    reviewer_id=user_reviewer_1["id"],
    reviewer_group_id=review_group_1["id"],
)
# %%
user_a = {
    "sub_id": str(uuid4()),
    "session_id": str(uuid4()),
    "request_data": {
        "version": 1,
        "user": {
            "age": 27,
            "country": "RU",
        }
    }
}
# %%
user_b = {
    "sub_id": str(uuid4()),
    "session_id": str(uuid4()),
    "request_data": {
        "version": 1,
        "user": {
            "age": 43,
            "country": "RU",
        }
    }
}
# %%
feature_1 = create_feature(
    feature_key=f"feature_a_{random_uuid_friendly_form()}",
    default_value="DEFAULT"
)
# %% [markdown]
# ## B2. Feature Flags и выдача вариантов
# %% [markdown]
# ### B2-1
# Система должна возвращать `default`, если активного эксперимента нет.
# %%
for i in range(100):
    assert get_feature(feature_1["featureKey"], user_a).value == "DEFAULT"

get_feature(feature_1["featureKey"], user_a)
# %%
experiment = create_experiment(
    feature_key=feature_1["featureKey"],
    name=f"Experiment for feature {feature_1['featureKey']} for user age > 30",
    audience_percentage=30,
    variants=[
        {
            "name": "a",
            "value": "a",
            "weight": 50,
        },
        {
            "name": "b",
            "value": "b",
            "weight": 50,
        }
    ],
    targeting_dsl="g.user.age > 30",
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD),
)
# %%
ex_current_version = get_current_version(experiment["id"])
# %%
submit_for_review(
    experiment["id"],
    ex_current_version["versionNumber"],
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD),
)
# %%
submit_review_decision(
    experiment["id"],
    ex_current_version["versionNumber"],
    decision="APPROVE",
    auth=get_user_token(user_reviewer_1["email"], GLOBAL_PASSWORD),
)
# %%
start_experiment(experiment["id"], auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD))
# %% [markdown]
# ### B2-2
# Система должна возвращать `default`, если пользователь не проходит правило участия.
# 
# Генерируем 100 одинаковых пользователей, меняется только id, всем по 27 лет, поэтому для всех не срабатывает эксперемент
# %%
has_not_default = False
for _ in range(100):
    data = user_a.copy()
    data["sub_id"] = str(uuid4())
    feature = get_feature(feature_1["featureKey"], data)
    has_not_default = has_not_default or (feature.value != "DEFAULT")

assert has_not_default == False
has_not_default
# %% [markdown]
# ### B2-3
# Система должна возвращать variant, если эксперимент применим.
# 
# То же самое, что и в B2-2, но пользователям больше 30 лет, поэтому правило срабатывает
# %%
has_not_default = False
for _ in range(100):
    data = user_b.copy()
    data["sub_id"] = str(uuid4())
    feature = get_feature(feature_1["featureKey"], data)
    has_not_default = has_not_default or (feature.value != "DEFAULT")

assert has_not_default == True
has_not_default
# %% [markdown]
# ### B2-4
# Система должна быть детерминированной при неизменной конфигурации
# 
# Находим пользователей из группы default и какого-нибудь варианта, проверяем, что поведение сохраняется
# %%
user_with_default = None
user_without_default = None
user_without_default_variant = None
for _ in range(100):
    data = user_b.copy()
    user_id = str(uuid4())
    data["sub_id"] = user_id
    feature = get_feature(feature_1["featureKey"], data)
    if feature.value == "DEFAULT":
        user_with_default = user_id
    else:
        user_without_default = user_id
        user_without_default_variant = feature.value

assert user_with_default is not None
assert user_without_default is not None
# %%
for _ in range(100):
    # Default user
    data = user_b.copy()
    data["sub_id"] = user_with_default
    feature = get_feature(
        feature_1["featureKey"],
        data,
    )
    assert feature.value == "DEFAULT"

    # Not default user
    data = user_b.copy()
    data["sub_id"] = user_without_default
    feature = get_feature(
        feature_1["featureKey"],
        data,
    )
    assert feature.value == user_without_default_variant, (feature.value, user_without_default_variant)
# %% [markdown]
# ### B2-5
# Система должна учитывать веса вариантов в раздаче.
# %%
iters = 1_000
# %%
variants_count = {
    "DEFAULT": 0,
    "a": 0,
    "b": 0
}

for _ in range(iters):
    data = user_b.copy()
    data["sub_id"] = str(uuid4())
    feature = get_feature(
        feature_1["featureKey"],
        data,
    )
    variants_count[feature.value] += 1
# %%
print("Actual")
print(json.dumps(variants_count, indent=2))

print("Required")
print(json.dumps({
    "DEFAULT": iters * 0.7,
    "a": iters * 0.15,
    "b": iters * 0.15,
}, indent=2))
# %% [markdown]
# ## B3. Эксперименты: жизненный цикл и ревью
# %% [markdown]
# ### B3-1
# Система должна поддерживать переход draft -> in_review.
# %%
feature_b3 = create_feature(
    feature_key=f"feature_b3_{random_uuid_friendly_form()}",
    default_value="DEFAULT_B3"
)
# %%
experiment_b3_1 = create_experiment(
    feature_key=feature_b3["featureKey"],
    name=f"B3-1 Test Experiment draft->in_review",
    audience_percentage=20,
    variants=[
        {"name": "a", "value": "a", "weight": 50},
        {"name": "b", "value": "b", "weight": 50}
    ],
    targeting_dsl="",
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD),
)
# %%
b3_1_current_version = get_current_version(
    experiment_b3_1["id"],
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
assert b3_1_current_version["status"] == "DRAFT", f"Expected DRAFT, got {b3_1_current_version['status']}"
print(f"B3-1 Initial status: {b3_1_current_version['status']}")
# %%
b3_1_submitted = submit_for_review(
    experiment_b3_1["id"],
    b3_1_current_version["versionNumber"],
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
b3_1_after_submit = get_current_version(
    experiment_b3_1["id"],
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
assert b3_1_after_submit["status"] == "IN_REVIEW", f"Expected IN_REVIEW, got {b3_1_after_submit['status']}"
print(f"B3-1 After submit for review: {b3_1_after_submit['status']}")
# %% [markdown]
# ### B3-2
# Система должна поддерживать переход in_review -> approved при соблюдении условий.
# %%
b3_2_review_decision = submit_review_decision(
    experiment_b3_1["id"],
    b3_1_current_version["versionNumber"],
    decision="APPROVE",
    comment="B3-2 Test approval",
    auth=get_user_token(user_reviewer_1["email"], GLOBAL_PASSWORD)
)
# %%
b3_2_after_approval = get_current_version(
    experiment_b3_1["id"],
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
assert b3_2_after_approval["status"] == "APPROVED", f"Expected APPROVED, got {b3_2_after_approval['status']}"
print(f"B3-2 After approval: {b3_2_after_approval['status']}")
# %% [markdown]
# ### B3-3
# Система должна блокировать запуск без достаточного числа одобрений.
# %%
user_experimenter_3 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "EXPERIMENTER",
    ]
)
# %%
review_group_2 = create_reviewer_group(
    f"Test review group f{uuid4()}",
    quorum_size=2
)
# %%
add_experimenter_to_reviewer_group(
    experimenter_id=user_experimenter_3["id"],
    reviewer_group_id=review_group_2["id"],
)
# %%
add_reviewer_to_reviewer_group(
    reviewer_id=user_reviewer_1["id"],
    reviewer_group_id=review_group_2["id"],
)
# %%
add_reviewer_to_reviewer_group(
    reviewer_id=user_reviewer_2["id"],
    reviewer_group_id=review_group_2["id"],
)
# %%
feature_b3 = create_feature(
    feature_key=f"feature_b3_2_{random_uuid_friendly_form()}",
    default_value="DEFAULT_B3"
)
# %%
experiment_b3_3 = create_experiment(
    feature_key=feature_b3["featureKey"],
    name=f"B3-3 Test Block Start Without Approval",
    audience_percentage=20,
    variants=[
        {"name": "a", "value": "a", "weight": 50},
        {"name": "b", "value": "b", "weight": 50}
    ],
    targeting_dsl="",
    auth=get_user_token(user_experimenter_3["email"], GLOBAL_PASSWORD)
)
# %%
b3_3_current_version = get_current_version(
    experiment_b3_3["id"],
    auth=get_user_token(user_experimenter_3["email"], GLOBAL_PASSWORD)
)
# %%
b3_3_start_response = try_start_experiment_without_assert(
    experiment_b3_3["id"],
    auth=get_user_token(user_experimenter_3["email"], GLOBAL_PASSWORD)
)

assert b3_3_start_response.status_code == 400, f"Expected error status, got {b3_3_start_response.status_code}"
print(f"B3-3 Start without approval returned: {b3_3_start_response.status_code}")
# %%
submit_for_review(
    experiment_b3_3["id"],
    b3_3_current_version["versionNumber"],
    auth=get_user_token(user_experimenter_3["email"], GLOBAL_PASSWORD)
)
# %%
submit_review_decision(
    experiment_b3_3["id"],
    b3_3_current_version["versionNumber"],
    "APPROVE",
    auth=get_user_token(user_reviewer_1["email"], GLOBAL_PASSWORD)
)
# %%
b3_3_start_response = try_start_experiment_without_assert(
    experiment_b3_3["id"],
    auth=get_user_token(user_experimenter_3["email"], GLOBAL_PASSWORD)
)

assert b3_3_start_response.status_code == 400, f"Expected error status, got {b3_3_start_response.status_code}"
print(f"B3-3 Start with only 1 approval returned: {b3_3_start_response.status_code}")
# %%
user_experimenter_3["id"]
# %%
submit_review_decision(
    experiment_b3_3["id"],
    b3_3_current_version["versionNumber"],
    "APPROVE",
    auth=get_user_token(user_reviewer_2["email"], GLOBAL_PASSWORD)
)
# %%
b3_3_start_response = start_experiment(
    experiment_b3_3["id"],
    auth=get_user_token(user_experimenter_3["email"], GLOBAL_PASSWORD)
)
# %% [markdown]
# Эксперимент смог запуститься только после двух одобрений (число равно quorum size)
# %% [markdown]
# ### B3-4
# Система должна блокировать недопустимые переходы статусов.
# %%
feature_b3 = create_feature(
    feature_key=f"feature_b3_{random_uuid_friendly_form()}",
    default_value="DEFAULT_B3"
)
# %%
experiment_b3_4 = create_experiment(
    feature_key=feature_b3["featureKey"],
    name=f"B3-4 Test Invalid Status Transitions",
    audience_percentage=20,
    variants=[
        {"name": "a", "value": "a", "weight": 50},
        {"name": "b", "value": "b", "weight": 50}
    ],
    targeting_dsl="",
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
b3_4_current_version = get_current_version(
    experiment_b3_4["id"],
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
b3_4_invalid_transition = try_invalid_status_transition(
    experiment_b3_4["id"],
    b3_4_current_version["versionNumber"],
    "start",
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
assert b3_4_invalid_transition.status_code in [400], f"Expected error status, got {b3_4_invalid_transition.status_code}"
print(f"B3-4 Invalid transition returned: {b3_4_invalid_transition.status_code}")
# %% [markdown]
# ### B3-5
# Система должна применять политику ревью к конкретным ролям/группам.
# %%
user_not_approver = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=["EXPERIMENTER"]
)
# %%
user_reviewer_not_in_review_group = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=["APPROVER"]
)
# %%
experiment_b3_5 = create_experiment(
    feature_key=feature_b3["featureKey"],
    name=f"B3-5 Test Review Policy Roles",
    audience_percentage=20,
    variants=[
        {"name": "a", "value": "a", "weight": 50},
        {"name": "b", "value": "b", "weight": 50}
    ],
    targeting_dsl="",
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
b3_5_current_version = get_current_version(
    experiment_b3_5["id"],
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
b3_5_submit = submit_for_review(
    experiment_b3_5["id"],
    b3_5_current_version["versionNumber"],
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
b3_5_unauthorized_review = try_submit_review_decision_without_assert(
    experiment_b3_5["id"],
    b3_5_current_version["versionNumber"],
    decision="APPROVE",
    comment="Unauthorized approval attempt",
    auth=get_user_token(user_not_approver["email"], GLOBAL_PASSWORD)
)

assert b3_5_unauthorized_review.status_code in [403,
                                                401], f"Expected 403/401, got {b3_5_unauthorized_review.status_code}"
print(f"B3-5 Unauthorized review returned: {b3_5_unauthorized_review.status_code}")
# %%
b3_5_unauthorized_review = try_submit_review_decision_without_assert(
    experiment_b3_5["id"],
    b3_5_current_version["versionNumber"],
    decision="APPROVE",
    comment="Unauthorized approval attempt",
    auth=get_user_token(user_reviewer_not_in_review_group["email"], GLOBAL_PASSWORD)
)
assert b3_5_unauthorized_review.status_code == 403, f"Expected 403/401, got {b3_5_unauthorized_review.status_code}"
print(f"B3-5 Unauthorized review returned: {b3_5_unauthorized_review.status_code}")
# %%
b3_5_after_unauthorized = get_current_version(
    experiment_b3_5["id"],
    auth=get_user_token(user_experimenter_1["email"], GLOBAL_PASSWORD)
)
# %%
assert b3_5_after_unauthorized[
           "status"] == "IN_REVIEW", f"Status should remain IN_REVIEW, got {b3_5_after_unauthorized['status']}"
print(f"B3-5 Status after unauthorized attempt: {b3_5_after_unauthorized['status']}")
# %% [markdown]
# ## B4. События и атрибуция
# %% [markdown]
# ### Prepare
# %%
user_exp_b4 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=["EXPERIMENTER"]
)

user_rev_b4 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=["APPROVER"]
)

review_group_b4 = create_reviewer_group(f"B4 Review Group {random_uuid_friendly_form()}")
add_experimenter_to_reviewer_group(user_exp_b4["id"], review_group_b4["id"])
add_reviewer_to_reviewer_group(user_rev_b4["id"], review_group_b4["id"])
# %%
feature_b4 = create_feature(
    feature_key=f"feature_b4_{random_uuid_friendly_form()}",
    default_value="DEFAULT_B4"
)
# %%
event_b4_click = create_event(
    event_key=f"event_b4_click_{random_uuid_friendly_form()}",
    name="B4 Click Event",
    description="Event for B4 validation tests",
    validation_scheme={
        "type": "object",
        "properties": {
            "age": {"type": "number"},
            "gender": {"type": "string"}
        },
        "required": ["age", "gender"]
    }
)
# %%
metric_b4_count = create_metric(
    metric_key=f"metric_b4_count_{random_uuid_friendly_form()}",
    description="Count of click events",
    dsl_expression=f"count(e.{event_b4_click['eventKey']})"
)
# %%
experiment_b4 = create_experiment(
    feature_key=feature_b4["featureKey"],
    name=f"B4 Experiment for attribution tests",
    audience_percentage=100,
    variants=[
        {"name": "a", "value": "a", "weight": 50},
        {"name": "b", "value": "b", "weight": 50}
    ],
    targeting_dsl="",
    auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD),
    metrics=[metric_b4_count["id"]]
)
# %%
exp_ver = get_current_version(experiment_b4["id"], auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD))
submit_for_review(experiment_b4["id"], exp_ver["versionNumber"],
                  auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD))
submit_review_decision(experiment_b4["id"], exp_ver["versionNumber"], "APPROVE",
                       auth=get_user_token(user_rev_b4["email"], GLOBAL_PASSWORD))
start_experiment(experiment_b4["id"], auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD))
# %% [markdown]
# ### B4-1
# Система должна валидировать типы полей входящего события.
# %%
valid_user = {
    "sub_id": str(uuid4()),
    "session_id": str(uuid4()),
    "request_data": {"version": 1, "user": {"age": 30, "country": "RU"}}
}

feature_resp = get_feature(feature_b4["featureKey"], valid_user)
assert feature_resp.value != "DEFAULT_B4", "User must be in experiment"
variant_id_b4 = feature_resp.variant_id
# %%
# Правильное событие
event_id_ok = str(uuid4())
resp_ok = send_event_raw(
    event_type=event_b4_click["eventKey"],
    subject_id=valid_user["sub_id"],
    session_id=valid_user["session_id"],
    event_id=event_id_ok,
    props={"age": 25, "gender": "male"},  # корректные типы
    variant_id=variant_id_b4,
    experiment_id=experiment_b4["id"]
)
assert resp_ok.success, f"Valid event rejected: {resp_ok}"
print("B4-1: Valid event accepted")
# %%
event_id_bad_type = str(uuid4())
success, err = try_send_event_without_assert(
    event_type=event_b4_click["eventKey"],
    subject_id=valid_user["sub_id"],
    session_id=valid_user["session_id"],
    event_id=event_id_bad_type,
    props={"age": "25", "gender": "male"},  # age должен быть number
    variant_id=variant_id_b4,
    experiment_id=experiment_b4["id"]
)
assert not success, "Event with wrong field type was accepted"
print(f"B4-1: Event with wrong type rejected (error: {err[:60]}...)")
# %% [markdown]
# ### B4-2
# Система должна валидировать обязательные поля события.
# %%
event_id_missing = str(uuid4())
success, err = try_send_event_without_assert(
    event_type=event_b4_click["eventKey"],
    subject_id=valid_user["sub_id"],
    session_id=valid_user["session_id"],
    event_id=event_id_missing,
    props={"age": 30},  # нет gender
    variant_id=variant_id_b4,
    experiment_id=experiment_b4["id"]
)
assert not success, "Event with missing required field was accepted"
print(f"B4-2: Event with missing required field rejected (error: {err[:60]}...)")
# %% [markdown]
# ### B4-3
# Система должна дедуплицировать дубликаты событий.
# %%
feature_b4_dup = create_feature(
    feature_key=f"feature_b4_dup_{random_uuid_friendly_form()}",
    default_value="DEFAULT"
)
event_b4_dup = create_event(
    event_key=f"event_b4_dup_{random_uuid_friendly_form()}",
    name="B4 Dedup Event",
    description="",
    validation_scheme={
        "type": "object",
        "properties": {"value": {"type": "string"}},
        "required": ["value"]
    }
)
metric_b4_dup = create_metric(
    metric_key=f"metric_b4_dup_{random_uuid_friendly_form()}",
    description="Dedup count",
    dsl_expression=f"count(e.{event_b4_dup['eventKey']})"
)
experiment_b4_dup = create_experiment(
    feature_key=feature_b4_dup["featureKey"],
    name="B4 Dedup Test",
    audience_percentage=100,
    variants=[{"name": "a", "value": "a", "weight": 100}],
    targeting_dsl="",
    auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD),
    metrics=[metric_b4_dup["id"]]
)
# %%
exp_ver_dup = get_current_version(experiment_b4_dup["id"], auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD))
submit_for_review(experiment_b4_dup["id"], exp_ver_dup["versionNumber"],
                  auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD))
submit_review_decision(experiment_b4_dup["id"], exp_ver_dup["versionNumber"], "APPROVE",
                       auth=get_user_token(user_rev_b4["email"], GLOBAL_PASSWORD))
start_experiment(experiment_b4_dup["id"], auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD))
# %%
dup_user = {
    "sub_id": str(uuid4()),
    "session_id": str(uuid4()),
    "request_data": {"version": 1, "user": {"age": 30}}
}
feature_resp_dup = get_feature(feature_b4_dup["featureKey"], dup_user)
variant_id_dup = feature_resp_dup.variant_id
# %% [markdown]
# Дублируем одинаковый event
# %%
time.sleep(3)
# %%
dup_event_id = str(uuid4())
created_time = int(time.time() * 1000)
for i in range(5):
    resp = send_event_raw(
        event_type=event_b4_dup["eventKey"],
        subject_id=dup_user["sub_id"],
        session_id=dup_user["session_id"],
        event_id=dup_event_id,  # одинаковый ID
        props={"value": "test"},
        variant_id=variant_id_dup,
        experiment_id=experiment_b4_dup["id"],
        created_at_unix_ms=created_time,
    )
    assert resp.success, f"Dedup send {i + 1} failed: {resp.error}"
# %%
time.sleep(2)
# %%
metrics_dup = complete_experiment(
    experiment_b4_dup["id"],
    auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD),
)
# %%
dup_metric_value = None
for m in metrics_dup.get("metricResults"):
    if m.get("metricName") == metric_b4_dup["metricKey"]:
        dup_metric_value = m.get("metricValue")
        break

assert dup_metric_value == 1, f"Expected count=1 after dedup, got {dup_metric_value}"
print(f"3 sends with same event_id → count={dup_metric_value}")
# %% [markdown]
# ### B4-4, B4-5
# - Система должна сохранять связь экспозиции с decision_id;
# - Система должна атрибутировать конверсию только при валидной связи с экспозицией.
# %%
feature_b4_dup = create_feature(
    feature_key=f"feature_b4_dup_{random_uuid_friendly_form()}",
    default_value="DEFAULT"
)
event_b4_view = create_event(
    event_key=f"event_b4_view_{random_uuid_friendly_form()}",
    name="B4 Dedup Event",
    description="",
    validation_scheme={
        "type": "object",
        "properties": {},
        "required": []
    }
)
event_b4_click = create_event(
    event_key=f"event_b4_view_{random_uuid_friendly_form()}",
    name="B4 Dedup Event",
    description="",
    validation_scheme={
        "type": "object",
        "properties": {},
        "required": []
    }
)

metric_b4_funnel = create_metric(
    metric_key=f"metric_b4_dup_{random_uuid_friendly_form()}",
    description="Dedup count",
    dsl_expression=f"funnel(e.{event_b4_view['eventKey']}, e.{event_b4_click['eventKey']}, 1d, [])"
)
experiment_b4_dup = create_experiment(
    feature_key=feature_b4_dup["featureKey"],
    name="B4 Dedup Test",
    audience_percentage=100,
    variants=[
        {"name": "a", "value": "a", "weight": 50},
        {"name": "b", "value": "b", "weight": 50}
    ],
    targeting_dsl="",
    auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD),
    metrics=[metric_b4_funnel["id"]]
)
# %%
exp_ver_dup = get_current_version(experiment_b4_dup["id"], auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD))
submit_for_review(experiment_b4_dup["id"], exp_ver_dup["versionNumber"],
                  auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD))
submit_review_decision(experiment_b4_dup["id"], exp_ver_dup["versionNumber"], "APPROVE",
                       auth=get_user_token(user_rev_b4["email"], GLOBAL_PASSWORD))
start_experiment(experiment_b4_dup["id"], auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD))
# %%
variant_a_id = None
variant_b_id = None

for _ in range(100):
    user_data = user_a.copy()
    user_data["sub_id"] = str(uuid4())
    feature = get_feature(feature_b4_dup["featureKey"], user_data)
    if feature.value == "a":
        variant_a_id = feature.variant_id
    else:
        variant_b_id = feature.variant_id

assert variant_a_id is not None
assert variant_b_id is not None
# %% [markdown]
# Отправим два набора событий:
# - Экспозиция не была с нужным вариантом
# - Экспозиция связана с нужным вариантом
# 
# В обоих вариантах есть событие конверсии (покупки). Так же по одной валидной свершившийся покупки и нет
# 
# То есть:
# - В первом случае конверсия 50% (3 просмотра, 2 покупки, но 1 просмотр не соответствует варианту, для одной покупки нет валидной экспозиции, 1 / 2 = 0.5
# - Во втором случае конверсия 66% (3 просмотра, 2 покупки, все валидное, 2 / 3 = 0.(6)
# %%
def get_user(user_data: dict) -> dict:
    buffer = user_data.copy()
    buffer["sub_id"] = str(uuid4())
    return buffer
# %%
def send_view_event(
        user: dict,
        experiment_id: str,
        variant_id: str
) -> None:
    res = send_event(
        CreateEventRequest(
            event_type=event_b4_view["eventKey"],
            created_at_unix_ms=int(time.time() * 1000),
            session_id=str(uuid4()),
            experiment_id=experiment_id,
            subject_id=user["sub_id"],
            variant_id=variant_id,
            event_id=str(uuid4()),
            props="{}",
        )
    )
    print(res)
    assert res.success, res
# %%
def send_buy_event(
        user: dict,
        experiment_id: str,
        variant_id: str
) -> None:
    res = send_event(
        CreateEventRequest(
            event_type=event_b4_click["eventKey"],
            created_at_unix_ms=int(time.time() * 1000),
            session_id=str(uuid4()),
            experiment_id=experiment_id,
            subject_id=user["sub_id"],
            variant_id=variant_id,
            event_id=str(uuid4()),
            props="{}",
        )
    )
    print(res)
    assert res.success, res
# %%
time.sleep(4)
# %%
# Variant a
user_1 = get_user(user_a)
user_2 = get_user(user_a)
user_3 = get_user(user_a)

send_view_event(user_1, str(uuid4()), str(uuid4()))  # Exposed event not in current context
send_buy_event(user_1, experiment_b4_dup["id"], variant_a_id)

send_view_event(user_2, experiment_b4_dup["id"], variant_a_id)
send_buy_event(user_2, experiment_b4_dup["id"], variant_a_id)

send_view_event(user_3, experiment_b4_dup["id"], variant_a_id)
# %%
# Variant b
user_1 = get_user(user_a)
user_2 = get_user(user_a)
user_3 = get_user(user_a)

send_view_event(user_1, experiment_b4_dup["id"], variant_b_id)
send_buy_event(user_1, experiment_b4_dup["id"], variant_b_id)

send_view_event(user_2, experiment_b4_dup["id"], variant_b_id)
send_buy_event(user_2, experiment_b4_dup["id"], variant_b_id)

send_view_event(user_3, experiment_b4_dup["id"], variant_b_id)
# %%
time.sleep(4)
# %%
metrics_dup = complete_experiment(
    experiment_b4_dup["id"],
    auth=get_user_token(user_exp_b4["email"], GLOBAL_PASSWORD),
)
# %%
conversion_a = [i["metricValue"] for i in metrics_dup["metricResults"] if i["variantId"] == variant_a_id][0]
conversion_b = [i["metricValue"] for i in metrics_dup["metricResults"] if i["variantId"] == variant_b_id][0]
assert abs(conversion_a - 50) < 1, conversion_a
assert abs(conversion_b - 66.6) < 1, conversion_b
print("Конверсия a:", conversion_a)
print("Конверсия b:", conversion_b)
# %% [markdown]
# ## B5. Устойчивость и safety-механики
# %% [markdown]
# ### B5-1, B5-2, B5-3, B5-4
# - Система должна хранить metric_key для guardrail-правила;
# - Система должна хранить порог guardrail-правила;
# - Система должна обнаруживать факт превышения порога guardrail;
# - Система должна выполнять выбранное действие после срабатывания guardrail.
# %%
feature_5 = create_feature(
    f"feature_5_{random_uuid_friendly_form()}",
    "DEFAULT"
)
event_5 = create_event(
    f"event_5_{random_uuid_friendly_form()}",
    "Event 5",
    "",
    {
        "type": "object",
        "properties": {}
    }
)
metric_5 = create_metric(
    f"metric_5_events_count_{random_uuid_friendly_form()}",
    "",
    f"count(e.{event_5['eventKey']})",
)
# %%
user_ex_5 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "EXPERIMENTER",
    ]
)
user_reviewer_5 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "APPROVER",
    ]
)
review_group_5 = create_reviewer_group(
    f"reviewer_5 {random_uuid_friendly_form()}",
)
add_reviewer_to_reviewer_group(
    user_reviewer_5["id"],
    review_group_5["id"],
)
add_experimenter_to_reviewer_group(
    user_ex_5["id"],
    review_group_5["id"],
)
# %%
experiment_5 = create_experiment(
    feature_key=feature_5["featureKey"],
    name=f"Experiment 5 {random_uuid_friendly_form()}",
    audience_percentage=100,
    variants=[
        {
            "name": "a",
            "value": "a",
            "weight": 50,
        },
        {
            "name": "b",
            "value": "b",
            "weight": 50,
        }
    ],
    guardrail=f"m.{metric_5['metricKey']} > 10",
    guardrail_check_frequency_sec=1,
    metrics=[metric_5["id"]],
    # Если метрика "кол-ва запросов" будет больше 10, то останавливаем эксперимент
    auth=get_user_token(
        user_ex_5["email"], GLOBAL_PASSWORD
    )
)
# %%
current_version_5 = get_current_version(
    experiment_5["id"],
)
# %%
submit_for_review(
    experiment_5["id"],
    current_version_5["versionNumber"],
    get_user_token(user_ex_5["email"], GLOBAL_PASSWORD),
)
submit_review_decision(
    experiment_5["id"],
    current_version_5["versionNumber"],
    "APPROVE",
    auth=get_user_token(user_reviewer_5["email"], GLOBAL_PASSWORD),
)
# %%
start_experiment(
    experiment_5["id"],
    auth=get_user_token(user_ex_5["email"], GLOBAL_PASSWORD),
)
# %%
user_data = user_a.copy()
user_data["sub_id"] = str(uuid4())
variant_id = get_feature(feature_5["featureKey"], user_data).variant_id
# %%
for _ in range(10):
    send_event(CreateEventRequest(
        event_type=event_5["eventKey"],
        created_at_unix_ms=int(time.time() * 1000),
        session_id=str(uuid.uuid4()),
        experiment_id=experiment_5["id"],
        subject_id=str(uuid.uuid4()),
        variant_id=variant_id,
        event_id=str(uuid.uuid4()),
        props="{}"
    ))
# %%
time.sleep(11)
# %%
current_version_5_after_10_events = get_current_version(
    experiment_5["id"],
    auth=get_user_token(user_ex_5["email"], GLOBAL_PASSWORD),
)
assert current_version_5_after_10_events["status"] == "RUNNING"
# %% [markdown]
# эксперимент все еще работает.
# Отправим еще один ивент и проверим, что он завершится
# %%
send_event(CreateEventRequest(
    event_type=event_5["eventKey"],
    created_at_unix_ms=int(time.time() * 1000),
    session_id=str(uuid.uuid4()),
    experiment_id=experiment_5["id"],
    subject_id=str(uuid.uuid4()),
    variant_id=variant_id,
    event_id=str(uuid.uuid4()),
    props="{}"
))
# %%
time.sleep(11)
# %%
current_version_5_after_10_events = get_current_version(
    experiment_5["id"],
    auth=get_user_token(user_ex_5["email"], GLOBAL_PASSWORD),
)
assert current_version_5_after_10_events["status"] == "COMPLETED"
# %% [markdown]
# Эксперимент автоматически был завершен
# %% [markdown]
# ### B5-5
# Система должна фиксировать срабатывание guardrail в аудите.
# %%
current_version_5_after_10_events["completionComment"]
# %% [markdown]
# В комментарии к завершению эксперимента подробно прописана информация о срабатывании guardrail
# %% [markdown]
# ### B5-6
# Система должна ограничивать постоянное участие пользователя в экспериментах.
# %%
feature_5_1 = create_feature(
    f"feature_5_1_{random_uuid_friendly_form()}",
    "DEFAULT"
)
feature_5_2 = create_feature(
    f"feature_5_2_{random_uuid_friendly_form()}",
    "DEFAULT"
)
# %%
experiment_5_1 = create_experiment(
    feature_key=feature_5_1["featureKey"],
    name=f"Experiment 5 {random_uuid_friendly_form()}",
    audience_percentage=100,
    variants=[
        {
            "name": "a",
            "value": "a",
            "weight": 100,
        },
    ],
    auth=get_user_token(user_ex_5["email"], GLOBAL_PASSWORD),
)
experiment_5_2 = create_experiment(
    feature_key=feature_5_2["featureKey"],
    name=f"Experiment 5 {random_uuid_friendly_form()}",
    audience_percentage=100,
    variants=[
        {
            "name": "a",
            "value": "a",
            "weight": 100,
        },
    ],
    auth=get_user_token(user_ex_5["email"], GLOBAL_PASSWORD),
)
# %%
current_version_5_1 = get_current_version(
    experiment_5_1["id"],
)
current_version_5_2 = get_current_version(
    experiment_5_2["id"],
)
# %%
submit_for_review(
    experiment_5_1["id"],
    current_version_5_1["versionNumber"],
    get_user_token(user_ex_5["email"], GLOBAL_PASSWORD),
)
submit_review_decision(
    experiment_5_1["id"],
    current_version_5_1["versionNumber"],
    "APPROVE",
    auth=get_user_token(user_reviewer_5["email"], GLOBAL_PASSWORD),
)

submit_for_review(
    experiment_5_2["id"],
    current_version_5_2["versionNumber"],
    get_user_token(user_ex_5["email"], GLOBAL_PASSWORD),
)
submit_review_decision(
    experiment_5_2["id"],
    current_version_5_2["versionNumber"],
    "APPROVE",
    auth=get_user_token(user_reviewer_5["email"], GLOBAL_PASSWORD),
)
# %%
start_experiment(
    experiment_5_1["id"],
    auth=get_user_token(user_ex_5["email"], GLOBAL_PASSWORD),
)
start_experiment(
    experiment_5_2["id"],
    auth=get_user_token(user_ex_5["email"], GLOBAL_PASSWORD),
)

# %% [markdown]
# Проверяем, что пользователи, после попадание в первый эксперимент, не могут попасть во второй
# %%
for _ in range(100):
    user_data = user_a.copy()
    user_data["sub_id"] = str(uuid4())
    feature = get_feature(
        feature_5_1["featureKey"],
        user_data,
    )
    assert feature.experiment_id != "00000000-0000-0000-0000-000000000000"
    assert feature.value != "DEFAULT"

    feature = get_feature(
        feature_5_2["featureKey"],
        user_data,
    )
    assert feature.experiment_id == "00000000-0000-0000-0000-000000000000"
    assert feature.value == "DEFAULT"
# %% [markdown]
# ## B6. Отчётность и принятие решения
# %% [markdown]
# ### B6-1, B6-2, B6-3
# - Система должна поддерживать фильтр отчёта по периоду;
# - Система должна показывать отчёт в разрезе вариантов;
# - Система должна показывать выбранные метрики эксперимента.
# %% [markdown]
# Создадим эксперимент с двумя метриками.
# Для простоты это будут простые подсчеты двух разных событий
# %%
user_ex_6 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "EXPERIMENTER",
    ]
)
user_reviewer_6 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "APPROVER",
    ]
)
review_group_6 = create_reviewer_group(
    f"reviewer_6 {random_uuid_friendly_form()}",
)
add_reviewer_to_reviewer_group(
    user_reviewer_6["id"],
    review_group_6["id"],
)
add_experimenter_to_reviewer_group(
    user_ex_6["id"],
    review_group_6["id"],
)
# %%
feature_6 = create_feature(
    f"feature_6_{random_uuid_friendly_form()}",
    "DEFAULT"
)
# %%
event_6_1 = create_event(
    f"event_6_{random_uuid_friendly_form()}",
    "Event 6",
    "",
    {
        "type": "object",
        "properties": {}
    }
)
metric_6_1 = create_metric(
    f"metric_6_events_count_{random_uuid_friendly_form()}",
    "",
    f"count(e.{event_6_1['eventKey']})",
)

event_6_2 = create_event(
    f"event_6_{random_uuid_friendly_form()}",
    "Event 6",
    "",
    {
        "type": "object",
        "properties": {}
    }
)
metric_6_2 = create_metric(
    f"metric_6_events_count_{random_uuid_friendly_form()}",
    "",
    f"count(e.{event_6_2['eventKey']})",
)
# %%
experiment_6 = create_experiment(
    feature_key=feature_6["featureKey"],
    name=f"Experiment 6 {random_uuid_friendly_form()}",
    audience_percentage=100,
    variants=[
        {
            "name": "a",
            "value": "a",
            "weight": 50,
        },
        {
            "name": "b",
            "value": "b",
            "weight": 50,
        }
    ],
    metrics=[metric_6_1["id"], metric_6_2["id"]],
    auth=get_user_token(
        user_ex_6["email"], GLOBAL_PASSWORD
    )
)
# %%
current_version_6 = get_current_version(
    experiment_6["id"],
)
# %%
submit_for_review(
    experiment_6["id"],
    current_version_6["versionNumber"],
    get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
submit_review_decision(
    experiment_6["id"],
    current_version_6["versionNumber"],
    "APPROVE",
    auth=get_user_token(user_reviewer_6["email"], GLOBAL_PASSWORD),
)
# %%
start_experiment(
    experiment_6["id"],
    auth=get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
# %%
variant_a_id = None
variant_b_id = None
for _ in range(100):
    user_data = user_a.copy()
    user_data["sub_id"] = str(uuid4())
    variant = get_feature(feature_6["featureKey"], user_data)
    if variant.value == "a":
        variant_a_id = variant.variant_id
    else:
        variant_b_id = variant.variant_id

assert variant_a_id is not None
assert variant_b_id is not None
# %% [markdown]
# Сделаем несколько ивентов.
# 
# Для первого типа:
# - 2 в первую минуту
# - 3 в следующую
# - 1
# - 1
# 
# Для второго типа:
# - Каждую минуту по одному
# 
# 
# Они так же будут в разных вариантах
# %%
t0 = datetime.now()
t0 = t0.replace(second=0)
t1 = t0.replace(second=30)
t2 = t1 + timedelta(minutes=1)
t3 = t1 + timedelta(minutes=2)
t4 = t1 + timedelta(minutes=3)
t5 = t0 + timedelta(minutes=3)
# %%
for _ in range(2):
    send_event(
        CreateEventRequest(
            event_type=event_6_1["eventKey"],
            created_at_unix_ms=int(t1.timestamp() * 1000),
            session_id=str(uuid4()),
            experiment_id=experiment_6["id"],
            subject_id=str(uuid4()),
            variant_id=variant_a_id,
            event_id=str(uuid4()),
            props="{}"
        )
    )

for _ in range(3):
    send_event(
        CreateEventRequest(
            event_type=event_6_1["eventKey"],
            created_at_unix_ms=int(t2.timestamp() * 1000),
            session_id=str(uuid4()),
            experiment_id=experiment_6["id"],
            subject_id=str(uuid4()),
            variant_id=variant_a_id,
            event_id=str(uuid4()),
            props="{}"
        )
    )

for _ in range(1):
    send_event(
        CreateEventRequest(
            event_type=event_6_1["eventKey"],
            created_at_unix_ms=int(t3.timestamp() * 1000),
            session_id=str(uuid4()),
            experiment_id=experiment_6["id"],
            subject_id=str(uuid4()),
            variant_id=variant_a_id,
            event_id=str(uuid4()),
            props="{}"
        )
    )

for _ in range(1):
    send_event(
        CreateEventRequest(
            event_type=event_6_1["eventKey"],
            created_at_unix_ms=int(t4.timestamp() * 1000),
            session_id=str(uuid4()),
            experiment_id=experiment_6["id"],
            subject_id=str(uuid4()),
            variant_id=variant_a_id,
            event_id=str(uuid4()),
            props="{}"
        )
    )
# %%
for _ in range(1):
    send_event(
        CreateEventRequest(
            event_type=event_6_2["eventKey"],
            created_at_unix_ms=int(t1.timestamp() * 1000),
            session_id=str(uuid4()),
            experiment_id=experiment_6["id"],
            subject_id=str(uuid4()),
            variant_id=variant_b_id,
            event_id=str(uuid4()),
            props="{}"
        )
    )

for _ in range(1):
    send_event(
        CreateEventRequest(
            event_type=event_6_2["eventKey"],
            created_at_unix_ms=int(t2.timestamp() * 1000),
            session_id=str(uuid4()),
            experiment_id=experiment_6["id"],
            subject_id=str(uuid4()),
            variant_id=variant_b_id,
            event_id=str(uuid4()),
            props="{}"
        )
    )

for _ in range(1):
    send_event(
        CreateEventRequest(
            event_type=event_6_2["eventKey"],
            created_at_unix_ms=int(t3.timestamp() * 1000),
            session_id=str(uuid4()),
            experiment_id=experiment_6["id"],
            subject_id=str(uuid4()),
            variant_id=variant_b_id,
            event_id=str(uuid4()),
            props="{}"
        )
    )

for _ in range(1):
    send_event(
        CreateEventRequest(
            event_type=event_6_2["eventKey"],
            created_at_unix_ms=int(t4.timestamp() * 1000),
            session_id=str(uuid4()),
            experiment_id=experiment_6["id"],
            subject_id=str(uuid4()),
            variant_id=variant_b_id,
            event_id=str(uuid4()),
            props="{}"
        )
    )
# %%
plot = get_plot(
    experiment_6["id"],
    current_version_6["versionNumber"],
    t0.astimezone(),
    t5.astimezone(),
    "MINUTE",
    1
)
# %%
plot
# %%
data = []
for metric in plot["metrics"]:
    for variant in metric["variantResults"]:
        for point in variant["points"]:
            data.append([metric["metricName"], variant["variantName"], point["timestamp"], point["value"]])
# %%
df = pd.DataFrame(
    data=data,
    columns=[
        "metricName",
        "variantName",
        "timestamp",
        "value",
    ]
)
df["timestamp"] = pd.to_datetime(df["timestamp"], format='ISO8601')
df
# %%
assert len(df) == 6
assert len(df[(df["variantName"] == "a") & (df["metricName"] == metric_6_1["metricKey"])]) == 3
assert len(df[(df["variantName"] == "b") & (df["metricName"] == metric_6_2["metricKey"])]) == 3
# %%
plt.figure(figsize=(14, 7))
sns.lineplot(
    df,
    x="timestamp",
    y="value",
    hue="variantName",
)
plt.show()
# %% [markdown]
# - Все заданные метрики посчитаны
# - Все подсчеты выполнены в данный период
# - Результат представлен в разрезе по вариантам
# %% [markdown]
# ### B6-4, B6-5
# - Система должна поддерживать фиксацию исхода эксперимента (rollout/rollback/no effect);
# - Система должна сохранять обоснование принятого решения.
# %% [markdown]
# Итак, завершим текущий эксперемент из предыдущих критериев с ROLLOUT, в таком случае обновится значение по умолчанию для фичи
# %%
complete_experiment(
    experiment_id=experiment_6["id"],
    auth=get_user_token(user_ex_6["email"], GLOBAL_PASSWORD)
)
# %%
archive_experiment(
    experiment_6["id"],
    decision="ROLLOUT",
    winner_variant=variant_a_id,
    comment="Успешный rollout первого решения"
)
# %%
current_version_6 = get_current_version(experiment_id=experiment_6["id"])
assert current_version_6["status"] == "ARCHIVED"
assert current_version_6["completionDecision"] == "ROLLOUT"
assert current_version_6["completionComment"] == "Успешный rollout первого решения"
# %%
print(json.dumps(current_version_6, indent=2, ensure_ascii=False))
# %%
user_data = user_a.copy()
user_data["sub_id"] = str(uuid4())
feature = get_feature(feature_6["featureKey"], user_data)
assert feature.value == "a"
assert feature.variant_id == "00000000-0000-0000-0000-000000000000"
assert feature.experiment_id == "00000000-0000-0000-0000-000000000000"
# %% [markdown]
# теперь rollback и no effect сразу
# %%
feature_6_1 = create_feature(
    f"feature_6_1_{random_uuid_friendly_form()}",
    "DEFAULT"
)
feature_6_2 = create_feature(
    f"feature_6_2_{random_uuid_friendly_form()}",
    "DEFAULT"
)
# %%
experiment_6_1 = create_experiment(
    feature_key=feature_6_1["featureKey"],
    name=f"Experiment 6 {random_uuid_friendly_form()}",
    audience_percentage=100,
    variants=[
        {
            "name": "a",
            "value": "a",
            "weight": 100,
        },
    ],
    auth=get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
experiment_6_2 = create_experiment(
    feature_key=feature_6_2["featureKey"],
    name=f"Experiment 6 {random_uuid_friendly_form()}",
    audience_percentage=100,
    variants=[
        {
            "name": "a",
            "value": "a",
            "weight": 100,
        },
    ],
    auth=get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
# %%
current_version_6_1 = get_current_version(
    experiment_6_1["id"],
)
current_version_6_2 = get_current_version(
    experiment_6_2["id"],
)
# %%
submit_for_review(
    experiment_6_1["id"],
    current_version_6_1["versionNumber"],
    get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
submit_review_decision(
    experiment_6_1["id"],
    current_version_6_1["versionNumber"],
    "APPROVE",
    auth=get_user_token(user_reviewer_6["email"], GLOBAL_PASSWORD),
)

submit_for_review(
    experiment_6_2["id"],
    current_version_6_2["versionNumber"],
    get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
submit_review_decision(
    experiment_6_2["id"],
    current_version_6_2["versionNumber"],
    "APPROVE",
    auth=get_user_token(user_reviewer_6["email"], GLOBAL_PASSWORD),
)
# %%
start_experiment(
    experiment_6_1["id"],
    auth=get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
start_experiment(
    experiment_6_2["id"],
    auth=get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)

# %% [markdown]
# Один завершаем как ROLLBACK, второй как NO_EFFECT
# %%
complete_experiment(
    experiment_6_1["id"],
    get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
archive_experiment(
    experiment_id=experiment_6_1["id"],
    decision="ROLLBACK",
    comment="Rollback",
    auth=get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
complete_experiment(
    experiment_6_2["id"],
    get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
archive_experiment(
    experiment_id=experiment_6_2["id"],
    decision="NO_EFFECT",
    comment="No effect",
    auth=get_user_token(user_ex_6["email"], GLOBAL_PASSWORD),
)
# %%
user_data = user_a.copy()
user_data["sub_id"] = str(uuid4())
feature = get_feature(feature_6_1["featureKey"], user_data)
assert feature.value == "DEFAULT"
assert feature.variant_id == "00000000-0000-0000-0000-000000000000"
assert feature.experiment_id == "00000000-0000-0000-0000-000000000000"

user_data = user_a.copy()
user_data["sub_id"] = str(uuid4())
feature = get_feature(feature_6_2["featureKey"], user_data)
assert feature.value == "DEFAULT"
assert feature.variant_id == "00000000-0000-0000-0000-000000000000"
assert feature.experiment_id == "00000000-0000-0000-0000-000000000000"
# %%
current_version_6_1 = get_current_version(experiment_id=experiment_6_1["id"])
assert current_version_6_1["status"] == "ARCHIVED"
assert current_version_6_1["completionDecision"] == "ROLLBACK"
assert current_version_6_1["completionComment"] == "Rollback"

current_version_6_2 = get_current_version(experiment_id=experiment_6_2["id"])
assert current_version_6_2["status"] == "ARCHIVED"
assert current_version_6_2["completionDecision"] == "NO_EFFECT"
assert current_version_6_2["completionComment"] == "No effect"
# %% [markdown]
# ## Notifier
# %%
user_ex_7 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "EXPERIMENTER",
    ]
)
user_reviewer_7 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "APPROVER",
    ]
)
review_group_7 = create_reviewer_group(
    f"reviewer_7 {random_uuid_friendly_form()}",
)
add_reviewer_to_reviewer_group(
    user_reviewer_7["id"],
    review_group_7["id"],
)
add_experimenter_to_reviewer_group(
    user_ex_7["id"],
    review_group_7["id"],
)
# %%
feature_7 = create_feature(
    f"feature_7_{random_uuid_friendly_form()}",
    "DEFAULT"
)
# %% [markdown]
# Создаем 3 канала и 4 правила
# 
# Каналы:
# - Телеграмм в лс
# - Телеграм в группу
# - Почта
# 
# Правила:
# - В ЛС тг:
#     - События перехода на ревью
#     - Событие с уровнем warning
# - В группу тг (https://t.me/+q1-95ZW_UY04M2Yy):
#     - Событие перехода на ревью с кастомным шаблоном
# - На почту:
#     - Declined события
#     - Rate limit одно событие в минуту
# %%
channel_tg_personal = create_channel(
    address="1729630908",
    channel_type="TELEGRAM",
    name=f"Sample Channel My TG {uuid4()}",
)
# %%
channel_tg_group = create_channel(
    address="-5132408531",
    channel_type="TELEGRAM",
    name=f"Sample Channel My TG {uuid4()}",
)
# %%
channel_email_smtp_1 = create_channel(
    address="target1@sample.com",
    channel_type="EMAIL",
    name=f"Sample Channel My EMAIL {uuid4()}",
)
# %%
create_notification_rule(
    "TG Personal For Review",
    event_type="experiment.sent_for_review",
    review_group_id=review_group_7["id"],
    channel_id=[
        channel_tg_personal["id"],
    ],
)
# %%
create_notification_rule(
    "TG Personal For Warning",
    severity="WARNING",
    review_group_id=review_group_7["id"],
    channel_id=[
        channel_tg_personal["id"],
    ],
)
# %%
create_notification_rule(
    "TG Group",
    event_type="experiment.sent_for_review",
    review_group_id=review_group_7["id"],
    channel_id=[
        channel_tg_group["id"],
    ],
    message_template="""
Новый эксперимент на ревью!
Эксперимент: {{ experiment_name }}
ID: {{ version_id }}
    """.strip()
)
# %%
create_notification_rule(
    "Email",
    event_type="experiment.declined",
    review_group_id=review_group_7["id"],
    channel_id=[
        channel_email_smtp_1["id"],
    ],
    rate_limit=1,
    rate_limit_window=60
)
# %% [markdown]
# Переводим в ревью 3 эксперимента.
# События удовлетворяют обоим правилам, поэтому отправок могло быть 6,
# но за счет дедупликации их всего 3
# 
# События приходят как в группу, так и в личные сообщения.
# В группу с кастомным шаблоном
# %%
experiments_7 = []

for _ in range(3):
    experiment = create_experiment(
        feature_key=feature_7["featureKey"],
        name=f"Experiment 7 {random_uuid_friendly_form()}",
        audience_percentage=100,
        variants=[
            {
                "name": "a",
                "value": "a",
                "weight": 50,
            },
            {
                "name": "b",
                "value": "b",
                "weight": 50,
            }
        ],
        auth=get_user_token(
            user_ex_7["email"], GLOBAL_PASSWORD
        )
    )
    current_experiment = get_current_version(
        experiment["id"]
    )
    submit_for_review(
        experiment["id"],
        current_experiment["versionNumber"],
        get_user_token(
            user_ex_7["email"], GLOBAL_PASSWORD
        )
    )
    experiments_7.append(experiment)
# %% [markdown]
# Переводим события в declined, событий 3,
# но за счет rate limit на почту придет только одно
# %%
for i in experiments_7:
    submit_review_decision(
        i["id"],
        1,
        "DECLINE",
        "Decline",
        get_user_token(
            user_reviewer_7["email"], GLOBAL_PASSWORD
        )
    )
# %% [markdown]
# # Other
# %%
0 / 0
# raise NotImplementedError()
# %%
user_experimenter_4 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "EXPERIMENTER",
    ]
)
# %%
user_reviewer_4 = create_user(
    email=random_email(),
    username=random_username(),
    password=GLOBAL_PASSWORD,
    roles=[
        "APPROVER",
    ]
)
# %%
review_group_4 = create_reviewer_group(
    f"Review group 4 {random_uuid_friendly_form()}"
)
# %%
add_reviewer_to_reviewer_group(
    user_reviewer_4["id"],
    review_group_4["id"]
)
# %%
add_experimenter_to_reviewer_group(
    user_experimenter_4["id"],
    review_group_4["id"]
)
# %%
feature_2 = create_feature(
    feature_key=f"feature_a_{random_uuid_friendly_form()}",
    default_value="DEFAULT"
)
# %%
events_1 = create_event(
    event_key=f"event_a_{random_uuid_friendly_form()}",
    name="Event 1",
    description="",
    validation_scheme={
        "type": "object",
        "properties": {
            "age": {
                "type": "number",
            },
            "gender": {
                "type": "string",
            }
        },
        "required": ["age", "gender"]
    }
)
# %%
metric_1 = create_metric(
    f"metric_a_{random_uuid_friendly_form()}",
    "",
    f"count(e.{events_1['eventKey']})"
)
# %%
experiment = create_experiment(
    feature_key=feature_2["featureKey"],
    name=f"Experiment for feature {feature_2['featureKey']} for user age > 30",
    audience_percentage=30,
    variants=[
        {
            "name": "a",
            "value": "a",
            "weight": 50,
        },
        {
            "name": "b",
            "value": "b",
            "weight": 50,
        }
    ],
    targeting_dsl="g.user.age > 30",
    auth=get_user_token(user_experimenter_4["email"], GLOBAL_PASSWORD),
    metrics=[
        metric_1["id"]
    ]
)
# %%
current_experiment_version = get_current_version(experiment["id"])
# %%
submit_for_review(
    experiment["id"],
    current_experiment_version["versionNumber"],
    auth=get_user_token(user_experimenter_4["email"], GLOBAL_PASSWORD)
)
# %%
submit_review_decision(
    experiment["id"],
    current_experiment_version["versionNumber"],
    "APPROVE",
    auth=get_user_token(user_reviewer_4["email"], GLOBAL_PASSWORD),
)
# %%
start_experiment(
    experiment["id"],
    auth=get_user_token(user_experimenter_4["email"], GLOBAL_PASSWORD),
)
# %%
variant_id = None
for _ in range(100):
    user_data = user_b.copy()
    user_data["sub_id"] = str(uuid4())
    feature = get_feature(feature_2["featureKey"], user_data)
    if feature.value != "DEFAULT":
        variant_id = feature.variant_id
        break

assert variant_id is not None, "You are not lucky"
# %%
send_event(
    CreateEventRequest(
        event_type=events_1["eventKey"],
        created_at_unix_ms=int(time.time() * 1000),
        session_id=str(uuid4()),
        subject_id=str(uuid4()),
        variant_id=variant_id,
        experiment_id=experiment["id"],
        event_id=str(uuid4()),
        props=json.dumps({
            "name": "afsd",
            "age": 27,
            "gender": "male"
        })
    )
)
# %%
complete_data = complete_experiment(
    experiment["id"],
    auth=get_user_token(user_experimenter_4["email"], GLOBAL_PASSWORD),
)
# %%
complete_data
# %%
0 / 0
# %%

# %%

# %%

# %%

# %%
create_event(
    event_key="item_view_event",
    name="Item view",
    description="Item view event",
    validation_scheme={
        "type": "object",
        "properties": {
            "item_id": {"type": "string"},
        },
        "required": ["item_id"],
    }
)
# %%
create_event(
    event_key="item_buy_event",
    name="Item buy",
    description="Item buy event",
    validation_scheme={
        "type": "object",
        "properties": {
            "item_id": {"type": "string"},
        },
        "required": ["item_id"],
    }
)
# %%

# %%

# %%

# %%

# %%

# %%

# %%

# %%

# %%
create_event(
    event_key="test",
    name="test",
    description="test",
    validation_scheme={
        "type": "object",
        "properties": {
            "name": {"type": "string"},
            "description": {"type": "string"},
        },
        "required": ["name", "description"],
    }
)
# %%
send_event(
    CreateEventRequest(
        event_type="test",
        created_at_unix_ms=int(time.time()),
        session_id=str(uuid4()),
        subject_id=str(uuid4()),
        variant_id=str(uuid4()),
        experiment_id=str(uuid4()),
        event_id=str(uuid4()),
        props=json.dumps({
            "name": "afsd",
            "description": "adfs"
        })
    )
)
# %%
create_metric(
    metric_key="test_count",
    description="test_count",
    dsl_expression="count(e.test)"
)
# %%
experiment_id = str(uuid4())
variants_id = [str(uuid4()), str(uuid4())]

for variant, count in zip(variants_id, [10, 15]):
    for _ in range(count):
        send_event(
            CreateEventRequest(
                event_type="test",
                created_at_unix_ms=int(time.time()),
                session_id=str(uuid4()),
                subject_id=str(uuid4()),
                variant_id=variant,
                event_id=str(uuid4()),
                experiment_id=experiment_id,
                props=json.dumps({
                    "name": "afsd",
                    "description": "adfs"
                })
            )
        )
# %%
experiment_id, variants_id
# %%
create_event(
    event_key="item_view_event",
    name="Item view",
    description="Item view event",
    validation_scheme={
        "type": "object",
        "properties": {
            "item_id": {"type": "string"},
        },
        "required": ["item_id"],
    }
)
# %%
create_event(
    event_key="item_buy_event",
    name="Item buy",
    description="Item buy event",
    validation_scheme={
        "type": "object",
        "properties": {
            "item_id": {"type": "string"},
        },
        "required": ["item_id"],
    }
)
# %%
create_metric(
    metric_key="item_funnel",
    description="Items Funnel",
    dsl_expression="funnel(e.item_view_event, e.item_buy_event, 1d, [item_id])"
)
# %%
item_1 = str(uuid4())
item_2 = str(uuid4())
item_3 = str(uuid4())
item_4 = str(uuid4())
# %%
sub1 = str(uuid4())
# %%
var1 = variants_id[0]

send_event(
    CreateEventRequest(
        event_type="item_view_event",
        created_at_unix_ms=int(time.time()),
        session_id=str(uuid4()),
        subject_id=sub1,
        variant_id=var1,
        event_id=str(uuid4()),
        experiment_id=experiment_id,
        props=json.dumps({
            "item_id": item_1
        })
    )
)

send_event(
    CreateEventRequest(
        event_type="item_buy_event",
        created_at_unix_ms=int(time.time()),
        session_id=str(uuid4()),
        subject_id=sub1,
        variant_id=var1,
        event_id=str(uuid4()),
        experiment_id=experiment_id,
        props=json.dumps({
            "item_id": item_2
        })
    )
)
# %%
send_event(
    CreateEventRequest(
        event_type="item_buy_event",
        created_at_unix_ms=int(time.time()),
        session_id=str(uuid4()),
        subject_id=sub1,
        variant_id=var1,
        event_id=str(uuid4()),
        experiment_id=experiment_id,
        props=json.dumps({
            "item_id": item_1
        })
    )
)
# %%
send_event(
    CreateEventRequest(
        event_type="item_buy_event",
        created_at_unix_ms=int(time.time()),
        session_id=str(uuid4()),
        subject_id=sub1,
        variant_id=var1,
        event_id=str(uuid4()),
        experiment_id=experiment_id,
        props=json.dumps({
            "item_id": item_3
        })
    )
)
send_event(
    CreateEventRequest(
        event_type="item_buy_event",
        created_at_unix_ms=int(time.time()),
        session_id=str(uuid4()),
        subject_id=sub1,
        variant_id=var1,
        event_id=str(uuid4()),
        experiment_id=experiment_id,
        props=json.dumps({
            "item_id": item_3
        })
    )
)
# %%
send_event(
    CreateEventRequest(
        event_type="item_view_event",
        created_at_unix_ms=int(time.time()),
        session_id=str(uuid4()),
        subject_id=sub1,
        variant_id=var1,
        event_id=str(uuid4()),
        experiment_id=experiment_id,
        props=json.dumps({
            "item_id": item_4
        })
    )
)