export function requestNotificationPermission() {
  if ('Notification' in window && Notification.permission === 'default') {
    Notification.requestPermission()
  }
}

export function sendBrowserNotification(title, body, url) {
  if ('Notification' in window && Notification.permission === 'granted') {
    const n = new Notification(title, {
      body,
      icon: '/favicon.ico',
      dir: 'rtl',
      lang: 'ar',
    })
    if (url) {
      n.onclick = () => { window.focus(); window.location.hash = url }
    }
  }
}
