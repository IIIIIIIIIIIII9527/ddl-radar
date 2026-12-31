import os
import sqlite3
from datetime import datetime
from pathlib import Path
from flask import Flask, abort, g, redirect, render_template, request
from rules import status, validate
from extract import ModelError, configured, extract

app = Flask(__name__)
app.config.update(DB=Path(__file__).with_name('radar.db'), MAX_CONTENT_LENGTH=65536,
                  TRUSTED_HOSTS=['localhost', '127.0.0.1'])


def db():
    if 'db' not in g:
        g.db = sqlite3.connect(app.config['DB'])
        g.db.row_factory = sqlite3.Row
        g.db.execute('''CREATE TABLE IF NOT EXISTS tasks (
            id INTEGER PRIMARY KEY AUTOINCREMENT, course TEXT NOT NULL,
            title TEXT NOT NULL, due TEXT NOT NULL, done INTEGER DEFAULT 0,
            UNIQUE(course,title,due))''')
    return g.db


@app.teardown_appcontext
def close_db(error):
    if 'db' in g:
        g.db.close()


@app.before_request
def check_origin():
    if request.method == 'POST' and request.headers.get('Origin', request.host_url[:-1]) != request.host_url[:-1]:
        abort(403)


@app.get('/')
def home(form=None, message='', notice=''):
    now = datetime.now()
    tasks = [dict(row, state=status(row, now)) for row in
             db().execute('SELECT * FROM tasks ORDER BY done,due,id')]
    if form is None:
        form = db().execute('SELECT * FROM tasks WHERE id=?', (request.args.get('edit'),)).fetchone()
    ready = configured()
    return render_template('index.html', tasks=tasks, form=form or {}, message=message,
                           notice=notice, ready=ready, now=now)


@app.post('/extract')
def preview():
    notice = request.form.get('notice', '')
    if not notice.strip() or len(notice) > 2000:
        return home({}, '请输入 1 至 2000 字的通知。', notice)
    try:
        draft = extract(notice)
    except ModelError as error:
        return home({}, str(error), notice)
    except Exception:
        # 服务错误可能含敏感信息，不向页面回显。
        return home({}, '提取失败，请检查模型配置或手动填写。', notice)
    return home(draft, '请对照原文核对课程和截止时间，确认后保存。', notice)


@app.post('/save')
def save():
    form = request.form
    try:
        data = validate(form)
        with db() as conn:
            if form.get('id'):
                cursor = conn.execute('UPDATE tasks SET course=:course,title=:title,due=:due WHERE id=:id',
                                      dict(data, id=form['id']))
                if not cursor.rowcount:
                    abort(404)
            else:
                conn.execute('INSERT INTO tasks(course,title,due) VALUES(:course,:title,:due)', data)
    except (ValueError, sqlite3.IntegrityError) as error:
        msg = str(error) if isinstance(error, ValueError) else '该作业已存在，请检查清单。'
        return home(form, msg, form.get('notice', ''))
    return redirect('/')


@app.post('/<int:task_id>/<action>')
def change(task_id, action):
    commands = {'toggle': 'UPDATE tasks SET done=1-done WHERE id=?',
                'delete': 'DELETE FROM tasks WHERE id=?'}
    if action not in commands:
        abort(404)
    with db() as conn:
        conn.execute(commands[action], (task_id,))
    return redirect('/')


if __name__ == '__main__':
    app.run(port=int(os.getenv('DDL_PORT', '8000')))
