import json
from datetime import datetime, timedelta
import pytest
import extract
from app import app, db
from rules import status, FORMAT

task = dict(course='软件工程', title='写规格', due='2030-01-01T08:00')


@pytest.fixture
def client(tmp_path, monkeypatch):
    monkeypatch.delenv('DEEPSEEK_API_KEY', raising=False)
    monkeypatch.delenv('DDL_API_KEY', raising=False)
    monkeypatch.setitem(app.config, 'DB', tmp_path / 'test.db')
    return app.test_client()


def rows():
    with app.app_context():
        return db().execute('SELECT * FROM tasks').fetchall()


def test_flow(client):
    client.post('/save', data=task)
    client.post('/save', data=task)
    assert len(rows()) == 1
    client.post('/save', data=dict(task, title='先做', due='2029-01-01T10:00'))
    page = app.test_client().get('/').text
    assert page.index('先做') < page.index('写规格')
    client.post('/2/toggle')
    page = client.get('/').text
    assert page.index('先做') > page.index('写规格')
    assert rows()[1]['done'] == 1
    client.post('/2/toggle')
    assert rows()[1]['done'] == 0
    assert '保存修改' in client.get('/?edit=2').text
    client.post('/save', data=dict(task, id='2', title='已改'))
    assert rows()[1]['title'] == '已改'
    client.post('/2/delete')
    assert len(rows()) == 1


@pytest.mark.parametrize('minutes,state', [(-1,'已逾期'), (0,'已逾期'), (1,'即将截止'),
                                         (1440,'即将截止'), (1441,'进行中')])
def test_time(minutes, state):
    now = datetime(2028, 2, 28, 12)
    item = dict(done=False, due=(now + timedelta(minutes=minutes)).strftime(FORMAT))
    assert status(item, now) == state
    assert status(dict(item, done=True), now) == '已完成'


@pytest.mark.parametrize('bad', [dict(course='  '), dict(title='a'*101), dict(due='2027-02-29T12:00'),
                                 dict(due='2028-02-30T00:00'), dict(due='2028-01-01T24:00')])
def test_bad(client, bad):
    assert 'role="alert"' in client.post('/save', data=dict(task, **bad)).text
    assert not rows()


@pytest.mark.parametrize('answer', [task, dict(task, due='')])
def test_preview(client, monkeypatch, answer):
    monkeypatch.setattr(extract, 'call_model', lambda text: json.dumps(answer))
    page = client.post('/extract', data={'notice':'通知原文'}).text
    assert '通知原文' in page and '写规格' in page and '请对照' in page
    assert not rows()


@pytest.mark.parametrize('answer', ['bad', '[]', '{}', json.dumps(dict(task, due='2030-02-30T10:00')),
                                   json.dumps(dict(task, done=True))])
def test_invalid_model(client, monkeypatch, answer):
    monkeypatch.setattr(extract, 'call_model', lambda text: answer)
    assert '提取失败' in client.post('/extract', data={'notice':'通知'}).text
    assert not rows()


def test_offline(client, monkeypatch):
    def timeout(text):
        raise TimeoutError
    for mode in ['offline', 'timeout']:
        if mode == 'timeout':
            monkeypatch.setattr(extract, 'call_model', timeout)
        page = client.post('/extract', data={'notice':'<script>通知</script>'}).text
        assert '提取失败' in page and '&lt;script&gt;通知' in page
    client.post('/save', data=task)
    assert len(rows()) == 1


def test_limits(client):
    assert '2000 字' in client.post('/extract', data={'notice':'字'*2001}).text
    assert client.post('/save', data=task, headers={'Origin':'https://other.example'}).status_code == 403
    assert not rows()
