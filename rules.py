from datetime import datetime, timedelta

FORMAT = "%Y-%m-%dT%H:%M"


def validate(data, draft=False):
    result = {}
    for key, label, limit in [('course', '课程', 40), ('title', '作业', 100), ('due', '截止时间', 16)]:
        value = data.get(key)
        if not isinstance(value, str) or len(value) > limit:
            raise ValueError(f'{label}格式错误或超过 {limit} 字')
        value = value.strip()
        if not draft and not value:
            raise ValueError(f'请填写{label}')
        if key == 'due' and value:
            try:
                parsed = datetime.strptime(value, FORMAT)
                if parsed.isoformat(timespec='minutes') != value:
                    raise ValueError
            except ValueError:
                raise ValueError('请填写有效的截止日期和时间') from None
        result[key] = value
    return result


def status(task, now):
    if task['done']:
        return '已完成'
    remaining = datetime.strptime(task['due'], FORMAT) - now
    if remaining <= timedelta(0):
        return '已逾期'
    if remaining <= timedelta(hours=24):
        return '即将截止'
    return '进行中'
