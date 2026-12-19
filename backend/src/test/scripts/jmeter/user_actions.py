"""User actions shared by the load and stress JMeter plans."""

from .summary_data import PERCENTILES, number, percentiles


# Contiguous steps in load.jmx and stress.jmx. A repeated request is a separate step, not a retry.
ACTIONS = {
    "Просмотр инцидента": "list-incidents get-incident-card",
    "Создание и изменение инцидента": "upload-file create-incident get-incident update-incident get-incident",
    "Изменение уровня угрозы": "set-threat-level get-saved-threat",
    "Добавление комментария": "list-comments-count create-comment get-saved-comment",
    "Просмотр оборудования": "list-equipment",
    "Добавление оборудования": "create-equipment get-saved-equipment",
    "Просмотр тендера": "list-tenders get-tender",
    "Изменение тендера": "update-tender get-saved-tender",
    "Просмотр аналитики": "analytics-incidents analytics-equipment analytics-detention-requests",
    "Просмотр заявки на заключение": "list-detentions get-detention",
    "Изменение заявки на заключение": "update-detention get-saved-detention",
    "Создание отчёта об очистке": "upload-file create-cleanup-report get-saved-cleanup",
    "Просмотр отчёта об очистке": "get-saved-cleanup",
}
SEQUENCES = {tuple(steps.split()): title for title, steps in ACTIONS.items()}
PREFIXES = {seq[:i] for seq in SEQUENCES for i in range(1, len(seq))}


def action_step(pending, sample, start):
    """Track a sequence within one thread and phase, including interrupted actions."""
    thread, phase = sample["threadName"], sample["phase"]
    step = sample["label"].split("/", 1)[-1]
    success = sample["success"] == "true"
    sequence, began, passed = pending.pop((thread, phase), ((), start, True))
    sequence += (step,)
    if sequence not in PREFIXES and sequence not in SEQUENCES:
        sequence, began, passed = (step,), start, True
    if sequence in PREFIXES:
        pending[thread, phase] = sequence, began, passed and success
    return sequence, began, passed and success, passed and not success


def completed_action(pending, sample, start, end):
    sequence, began, passed, _ = action_step(pending, sample, start)
    if sequence in SEQUENCES:
        return SEQUENCES[sequence], end - began, passed


def role_table(roles, users, requests, errors, actions, rate):
    rows = [[roles[k], len(users[k]), number(requests[k]), number(errors[k]), rate(requests[k]),
             number(actions[k]), rate(actions[k])] for k in roles]
    rows.append(["Все роли", sum(map(len, users.values())), number(requests.total()), number(errors.total()),
                 rate(requests.total()), number(actions.total()), rate(actions.total())])
    return {
        "type": "table", "title": "Результаты по ролям", "repeatTitle": True,
        "columns": ["Роль", "Пользователи", "Запросы", "Запросы\nс ошибкой", "Запр./с", "Операции", "Опер./с"],
        "widths": [133, 86, 62, 76, 49, 61, 49], "cellPadding": 4,
        "rows": rows, "totalRow": True,
    }


def operation_table(durations, failures, heading):
    rows = []
    for title in durations.keys() | failures.keys():
        times = durations[title]
        rows.append([title, number(len(times) + failures[title]), failures[title], *percentiles(times),
                     max(times) if times else "—"])
    p95 = 3 + PERCENTILES.index(95)
    rows.sort(key=lambda row: (-(row[p95] if row[p95] != "—" else -1), row[0]))
    return {
        "type": "table", "title": heading,
        "columns": ["Операция", "Всего", "Ошибки", *[f"P{p}" for p in PERCENTILES], "Макс."],
        "widths": [178, 52, 56, 44, 44, 44, 44, 49], "cellPadding": 4,
        "highlightColumns": [3, 4, 5, 6], "rows": rows,
    }
