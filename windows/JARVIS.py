import json, os, subprocess, sys, webbrowser
from pathlib import Path
from datetime import datetime
from PySide6.QtCore import Qt, QTimer, QEasingCurve, QPropertyAnimation
from PySide6.QtWidgets import (QApplication,QMainWindow,QWidget,QLabel,QPushButton,QLineEdit,
 QVBoxLayout,QHBoxLayout,QGridLayout,QStackedWidget,QListWidget,QFileDialog,QMessageBox,QFrame,QInputDialog)

DATA=Path(os.getenv("APPDATA",str(Path.home()))) / "JarvisDesktop"
DATA.mkdir(parents=True,exist_ok=True)
DB=DATA/"commands.json"

STYLE="""
QWidget{background:#071526;color:#eaf7ff;font-family:'Segoe UI';font-size:14px}
QFrame#card{background:#102944;border:1px solid #20547b;border-radius:20px}
QLabel#brand{font-size:25px;font-weight:800;color:#71dcff}
QLabel#clock{font-size:58px;font-weight:700;color:#74e0ff}
QLabel#heading{font-size:30px;font-weight:700;color:#f2fbff}
QLabel#muted{color:#91b6d1}
QPushButton{background:#123b5c;border:1px solid #2876a5;border-radius:12px;padding:12px 16px}
QPushButton:hover{background:#18547b;border-color:#65d9ff}
QPushButton#primary{background:#087ebd;border:1px solid #56d7ff;font-weight:700}
QLineEdit,QListWidget{background:#091d31;border:1px solid #285778;border-radius:11px;padding:11px}
"""

def read_db():
    try:return json.loads(DB.read_text(encoding="utf-8"))
    except:return []

def write_db(items): DB.write_text(json.dumps(items,ensure_ascii=False,indent=2),encoding="utf-8")

class Jarvis(QMainWindow):
    def __init__(self):
        super().__init__(); self.setWindowTitle("J.A.R.V.I.S."); self.resize(1120,760); self.setMinimumSize(900,650)
        self.items=read_db(); self.pages=QStackedWidget(); self.setCentralWidget(self.pages)
        self.pages.addWidget(self.home()); self.pages.addWidget(self.commands()); self.pages.addWidget(self.settings())
        self.setStyleSheet(STYLE); self.tick=QTimer(self); self.tick.timeout.connect(self.update_clock); self.tick.start(1000)
        self.refresh()

    def card(self):
        x=QFrame(); x.setObjectName("card"); return x
    def nav(self):
        row=QHBoxLayout()
        for title,index in [("Главная",0),("Мои команды",1),("Настройки",2)]:
            b=QPushButton(title); b.clicked.connect(lambda _,i=index:self.pages.setCurrentIndex(i)); row.addWidget(b)
        return row
    def home(self):
        w=QWidget(); l=QVBoxLayout(w); top=QHBoxLayout()
        brand=QLabel("J.A.R.V.I.S."); brand.setObjectName("brand")
        online=QLabel("● SYSTEM ONLINE"); online.setStyleSheet("color:#66e8b6;font-weight:700")
        top.addWidget(brand); top.addStretch(); top.addWidget(online); l.addLayout(top)
        hero=self.card(); h=QVBoxLayout(hero); h.setContentsMargins(30,26,30,26)
        k=QLabel("ПЕРСОНАЛЬНЫЙ ГОЛОСОВОЙ ПОМОЩНИК"); k.setObjectName("muted"); h.addWidget(k)
        welcome=QLabel("Добро пожаловать."); welcome.setObjectName("heading"); h.addWidget(welcome)
        self.clock=QLabel("--:--:--"); self.clock.setObjectName("clock"); h.addWidget(self.clock)
        self.date=QLabel(""); self.date.setObjectName("muted"); h.addWidget(self.date)
        self.pulse=QLabel("◉   ОЖИДАЮ КОМАНДУ"); self.pulse.setAlignment(Qt.AlignCenter)
        self.pulse.setStyleSheet("font-size:19px;letter-spacing:4px;color:#65d9ff;padding:22px"); h.addWidget(self.pulse)
        self.anim=QPropertyAnimation(self.pulse,b"windowOpacity",self); self.anim.setDuration(1400); self.anim.setStartValue(.45); self.anim.setEndValue(1.0); self.anim.setEasingCurve(QEasingCurve.InOutSine); self.anim.setLoopCount(-1); self.anim.start()
        l.addWidget(hero,1)
        grid=QGridLayout()
        weather=self.card(); wl=QVBoxLayout(weather); wl.addWidget(QLabel("ПОГОДА",objectName="muted"))
        wl.addWidget(QLabel("Геолокация и прогноз подключаются следующим обновлением."))
        wl.addWidget(QLabel("Приложение запросит доступ Windows к местоположению.",objectName="muted")); grid.addWidget(weather,0,0)
        quick=self.card(); q=QVBoxLayout(quick); q.addWidget(QLabel("БЫСТРЫЙ ЗАПУСК",objectName="muted"))
        r=QHBoxLayout()
        for name,cmd in [("Блокнот","открой блокнот"),("Калькулятор","открой калькулятор"),("Мои команды",None)]:
            b=QPushButton(name)
            if cmd:b.clicked.connect(lambda _,c=cmd:self.execute(c))
            else:b.clicked.connect(lambda:self.pages.setCurrentIndex(1))
            r.addWidget(b)
        q.addLayout(r); grid.addWidget(quick,0,1); l.addLayout(grid)
        line=QHBoxLayout(); self.entry=QLineEdit(); self.entry.setPlaceholderText("Введите команду: открой блокнот / выключи компьютер")
        self.entry.returnPressed.connect(self.submit); go=QPushButton("Выполнить"); go.setObjectName("primary"); go.clicked.connect(self.submit)
        line.addWidget(self.entry,1); line.addWidget(go); l.addLayout(line); l.addLayout(self.nav()); self.update_clock(); return w
    def commands(self):
        w=QWidget(); l=QVBoxLayout(w); t=QLabel("МОИ КОМАНДЫ"); t.setObjectName("heading"); l.addWidget(t)
        l.addWidget(QLabel("Добавляй приложения и назначай им собственные фразы.",objectName="muted"))
        self.list=QListWidget(); l.addWidget(self.list,1)
        r=QHBoxLayout()
        for title,fn in [("＋ Добавить EXE",self.add),("Запустить",self.run_selected),("Удалить",self.remove)]:
            b=QPushButton(title); b.clicked.connect(fn); r.addWidget(b)
        l.addLayout(r); l.addLayout(self.nav()); return w
    def settings(self):
        w=QWidget(); l=QVBoxLayout(w); t=QLabel("НАСТРОЙКИ"); t.setObjectName("heading"); l.addWidget(t)
        l.addWidget(QLabel("Windows 11 • Тёмная тема • Русский интерфейс\nМузыкальный раздел отключён.\nГолосовое управление, погода и геолокация будут подключены отдельным этапом."))
        l.addStretch(); l.addLayout(self.nav()); return w
    def update_clock(self):
        n=datetime.now(); self.clock.setText(n.strftime("%H:%M:%S")); self.date.setText(n.strftime("%d.%m.%Y  •  "+n.strftime("%A")))
    def refresh(self):
        self.list.clear()
        for x in self.items:self.list.addItem(f'{x["phrase"]}  →  {x["path"]}')
    def add(self):
        path,_=QFileDialog.getOpenFileName(self,"Выбери программу",str(Path.home()),"Программы (*.exe)")
        if not path:return
        phrase,ok=QInputDialog.getText(self,"Новая команда","Фраза запуска (например: открой Word)")
        if ok and phrase.strip():
            self.items.append({"phrase":phrase.strip().lower(),"path":path}); write_db(self.items); self.refresh()
    def run_selected(self):
        i=self.list.currentRow()
        if i>=0:self.launch(self.items[i]["path"])
    def remove(self):
        i=self.list.currentRow()
        if i>=0:self.items.pop(i); write_db(self.items); self.refresh()
    def launch(self,path):
        try:os.startfile(path)
        except Exception as e:QMessageBox.warning(self,"Ошибка запуска",str(e))
    def submit(self):
        s=self.entry.text().strip().lower(); self.entry.clear(); self.execute(s)
    def execute(self,s):
        for x in self.items:
            if s==x["phrase"]:self.launch(x["path"]); return
        if s in ("открой блокнот","открой notepad"):subprocess.Popen(["notepad.exe"]); return
        if s in ("открой калькулятор","открой калькулятор windows"):subprocess.Popen(["calc.exe"]); return
        if s in ("открой браузер","открой chrome","открой гугл"):
            webbrowser.open("https://www.google.com"); return
        actions={"выключи компьютер":"shutdown /s /t 30","перезагрузи компьютер":"shutdown /r /t 30","отмени выключение":"shutdown /a"}
        if s in actions:
            if QMessageBox.question(self,"Подтверждение",f"Выполнить: {s}?",QMessageBox.Yes|QMessageBox.No,QMessageBox.No)==QMessageBox.Yes:
                subprocess.Popen(actions[s].split(),creationflags=subprocess.CREATE_NO_WINDOW); return
        if s=="спящий режим":
            if QMessageBox.question(self,"Подтверждение","Перевести компьютер в спящий режим?",QMessageBox.Yes|QMessageBox.No,QMessageBox.No)==QMessageBox.Yes:
                subprocess.Popen(["rundll32.exe","powrprof.dll,SetSuspendState","0,1,0"]); return
        QMessageBox.information(self,"J.A.R.V.I.S.","Команда пока не настроена. Добавь программу во вкладке «Мои команды».")

if __name__=="__main__":
    app=QApplication(sys.argv); win=Jarvis(); win.show(); sys.exit(app.exec())
