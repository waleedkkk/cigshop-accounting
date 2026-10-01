import threading
import queue
from flask import Flask, render_template, request, Response, jsonify
from config import OWNER_PHONE
from seed_engine import reset, seed
from scenarios import SCENARIOS

app = Flask(__name__)
_log_queue = queue.Queue()
_stop_flag = threading.Event()


@app.route("/")
def index():
    first_scenario = next(iter(SCENARIOS))
    return render_template("index.html", scenarios=SCENARIOS, owner_phone=OWNER_PHONE, first_scenario=first_scenario)


@app.route("/reset", methods=["POST"])
def do_reset():
    _stop_flag.clear()
    with _log_queue.mutex:
        _log_queue.queue.clear()

    def run():
        def log(msg):
            _log_queue.put(msg)
        reset(OWNER_PHONE, log)

    threading.Thread(target=run, daemon=True).start()
    return jsonify({"status": "started"})


@app.route("/seed", methods=["POST"])
def do_seed():
    scenario_key = request.json.get("scenario", "small")
    _stop_flag.clear()
    with _log_queue.mutex:
        _log_queue.queue.clear()

    def run():
        def log(msg):
            if _stop_flag.is_set():
                return
            _log_queue.put(msg)
        seed(scenario_key, OWNER_PHONE, log)

    threading.Thread(target=run, daemon=True).start()
    return jsonify({"status": "started"})


@app.route("/stop", methods=["POST"])
def do_stop():
    _stop_flag.set()
    _log_queue.put("⏹ تم إيقاف العملية")
    return jsonify({"status": "stopped"})


@app.route("/stream")
def stream():
    def generate():
        while True:
            try:
                msg = _log_queue.get(timeout=30)
                yield f"data: {msg}\n\n"
                if msg.startswith("🎉") or msg.startswith("✅ اكتملت") or msg.startswith("⏹"):
                    break
            except Exception:
                yield "data: ping\n\n"
    return Response(generate(), mimetype="text/event-stream",
                    headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"})


if __name__ == "__main__":
    app.run(debug=True, port=5000, threaded=True)