import sys
from PySide6.QtCore import QUrl
from PySide6.QtGui import QIcon
from PySide6.QtWidgets import QApplication, QMainWindow
from PySide6.QtWebEngineWidgets import QWebEngineView

APP_URL = "https://tiktok-live-assistant-production-ba932767.up.railway.app"

class UnyilWindow(QMainWindow):
    def __init__(self):
        super().__init__()
        self.setWindowTitle("UNYIL ASISTEN - TikTok LIVE Assistant")
        self.resize(520, 820)
        self.setMinimumSize(360, 560)
        self.setWindowIcon(QIcon("unyil_logo.ico"))
        self.browser = QWebEngineView(self)
        self.browser.setUrl(QUrl(APP_URL))
        self.setCentralWidget(self.browser)

if __name__ == "__main__":
    app = QApplication(sys.argv)
    app.setApplicationName("UNYIL ASISTEN")
    window = UnyilWindow()
    window.show()
    sys.exit(app.exec())
