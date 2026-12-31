import io
import json
from urllib.error import HTTPError

import pytest
import extract
from app import app


@pytest.fixture
def mock_api(monkeypatch):
    monkeypatch.setenv('DEEPSEEK_API_KEY', 'test-only')
    monkeypatch.setenv('DDL_API_URL', 'https://example.invalid/')
    monkeypatch.setattr(extract, 'build_opener', lambda handler: mock_api)
    return mock_api


def test_deepseek_request(mock_api):
    draft = {'course': '软件工程', 'title': '项目报告', 'due': '2028-02-29T19:00'}

    def respond(req, timeout):
        assert req.full_url == 'https://api.deepseek.com/chat/completions'
        assert req.get_header('Authorization') == 'Bearer test-only'
        assert timeout == 30
        payload = json.loads(req.data)
        assert payload['messages'][1] == {'role': 'user', 'content': '通知原文'}
        assert '星期' in payload['messages'][0]['content']
        assert payload['model'] == 'deepseek-flash'
        assert payload['thinking']['type'] == 'disabled'
        assert payload['response_format']['type'] == 'json_object'
        choice = {'finish_reason': 'stop', 'message': {'content': json.dumps(draft)}}
        return io.BytesIO(json.dumps({'choices': [choice]}).encode())

    mock_api.open = respond
    assert extract.extract('通知原文') == draft


@pytest.mark.parametrize('code,msg', [(401,'密钥无效'), (402,'余额不足'), (429,'频繁'), (503,'暂不可用')])
def test_safe_failure(mock_api, monkeypatch, tmp_path, code, msg):
    def fail(req, timeout):
        raise HTTPError(req.full_url, code, 'secret-error', {}, None)
    mock_api.open = fail
    monkeypatch.setitem(app.config, 'DB', tmp_path / 'error.db')
    page = app.test_client().post('/extract', data={'notice': '通知原文'}).text
    assert msg in page and '通知原文' in page
    assert 'secret-error' not in page and 'test-only' not in page


def test_truncated_response(mock_api):
    mock_api.open = lambda req, timeout: io.BytesIO(b'{"choices":[{"finish_reason":"length"}]}')
    with pytest.raises(extract.ModelError):
        extract.extract('通知')
