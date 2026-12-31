import json
import os
from datetime import datetime
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, HTTPRedirectHandler, build_opener
from urllib.parse import urlsplit
from rules import validate

DEEPSEEK_URL = 'https://api.deepseek.com/chat/completions'
PROMPT = (Path(__file__).parent / 'android/assets/prompt.txt').read_text(encoding='utf-8')


class ModelError(Exception):
    """Only messages safe to show in the UI."""


def configured():
    return bool(os.getenv('DEEPSEEK_API_KEY') or
                (os.getenv('DDL_API_KEY') and os.getenv('DDL_MODEL')))


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def call_model(text):
    deepseek = os.getenv('DEEPSEEK_API_KEY', '').strip()
    if deepseek:
        url, key, model = DEEPSEEK_URL, deepseek, 'deepseek-flash'
    else:
        url = os.getenv('DDL_API_URL', 'https://api.openai.com/v1/chat/completions')
        key, model = os.getenv('DDL_API_KEY'), os.getenv('DDL_MODEL')
    if not key or not model or urlsplit(url).scheme != 'https':
        raise ModelError('提取失败，请配置 DEEPSEEK_API_KEY 或手动填写。')
    now = datetime.now()
    prompt = PROMPT + f'\n参考本地时间：{now:%Y-%m-%d %H:%M} 星期{"一二三四五六日"[now.weekday()]}'
    body = {'model': model, 'messages': [{'role': 'system', 'content': prompt},
                                         {'role': 'user', 'content': text}]}
    if deepseek:
        body.update(response_format={'type': 'json_object'}, thinking={'type': 'disabled'},
                    max_tokens=512, stream=False)
    req = Request(url, json.dumps(body).encode(),
                  {'Content-Type': 'application/json', 'Authorization': 'Bearer ' + key})
    try:
        with build_opener(NoRedirect()).open(req, timeout=30) as response:
            result = json.loads(response.read(65536))
    except HTTPError as exc:
        reason = {401: '密钥无效', 403: '无访问权限', 402: '账户余额不足',
                  429: '调用过于频繁'}.get(exc.code, '服务暂不可用')
        raise ModelError(f'提取失败，{reason}。仍可手动填写。') from None
    choice = result['choices'][0]
    if deepseek and choice.get('finish_reason') != 'stop':
        raise ModelError('提取失败，返回内容不完整。请重试或手动填写。')
    return choice['message']['content']


def extract(text):
    data = json.loads(call_model(text))
    if not isinstance(data, dict) or set(data) != {'course', 'title', 'due'}:
        raise ValueError
    return validate(data, draft=True)
