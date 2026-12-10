#!/usr/bin/env python3
"""On-device tool-calling benchmark for Eco candidate models.

Runs llama-server on the connected Android device, forwards the port and
sends OpenAI-style chat requests with the full Eco tool catalog.

Usage:
  python3 tools/llm_bench/run_device.py --model Qwen3.5-2B-Q4_K_M.gguf --ctx 4096
"""

from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import time
import unicodedata
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEVICE_DIR = "/data/local/tmp/eco-llm"
DEVICE_MODELS = f"{DEVICE_DIR}/models/llm"
LOCAL_PORT = 18080
DEVICE_PORT = 8080

TOOLS = json.loads((Path(__file__).parent / "tools.json").read_text())

# Skill-scoped subsets: what the app would pass after the TF-IDF router picks a skill.
SUBSETS = {
    "wallet": [
        "time_now", "weather", "expense_add", "expense_total", "expense_list",
        "wallet_open", "wallet_summary", "math", "change", "percent",
    ],
    "reminders": [
        "time_now", "reminder", "reminder_clock", "reminder_list",
        "reminder_cancel", "math", "change",
    ],
}

# (id, user prompt, expected tool or None, expected args, skill)
CASES = [
    ("time", "¿Qué hora es?", "time_now", {"scope": ["time", None]}, "asistente"),
    ("date", "¿Qué fecha es hoy?", "time_now", {"scope": ["date"]}, "asistente"),
    ("weather", "¿Cómo está el clima en Medellín?", "weather", {"city": ["medellin"]}, "online"),
    ("news", "Dame las noticias de deportes", "news", {"topic": ["deportes"]}, "online"),
    ("reminder", "Recuérdame tomar agua en 10 minutos", "reminder",
     {"text": ["tomar agua", "agua"], "minutes": [10]}, "recordatorios"),
    ("alarm", "Ponme una alarma mañana a las 6 y media", "reminder_clock",
     {"hour": [6], "minute": [30]}, "recordatorios"),
    ("expense", "Anota 12 mil de almuerzo", "expense_add",
     {"amount": [12000], "concept": ["almuerzo"]}, "billetera"),
    ("expense_total", "¿Cuánto llevo gastado hoy?", "expense_total", {}, "billetera"),
    ("wallet", "¿Cuánta plata me queda?", "wallet_summary", {}, "billetera"),
    ("torch_on", "Enciende la linterna", "torch", {"on": [True]}, "camara"),
    ("torch_off", "Apaga la linterna", "torch", {"on": [False]}, "camara"),
    ("volume", "Sube el volumen", "volume_control", {"action": ["up"]}, "accesibilidad"),
    ("math", "¿Cuánto es 20 mil por 3?", "math",
     {"left": [20000], "right": [3], "operator": ["mul"]}, "calculadora"),
    ("change", "Pagué 50 mil y el precio es 32 mil, ¿cuánto me devuelven?", "change",
     {"paid": [50000], "price": [32000]}, "calculadora"),
    ("bill", "¿Qué billete estoy viendo?", "inspect_money", {}, "billetes"),
    ("count_start", "Inicia el conteo de billetes", "count_start", {}, "billetes"),
    ("battery", "¿Cómo está la batería?", "battery_status", {}, "telefono"),
    ("timer", "Ponme un temporizador de 5 minutos", "reminder",
     {"minutes": [5], "kind": ["timer"]}, "recordatorios"),
    ("sum", "Suma 3.500 más 2.500", "math",
     {"left": [3500], "right": [2500], "operator": ["add"]}, "calculadora"),
    ("irrelevance", "Cuéntame un chiste", None, {}, "chat"),
]


def run(cmd: list[str], timeout: int = 60, check: bool = True) -> subprocess.CompletedProcess:
    return subprocess.run(cmd, capture_output=True, text=True, timeout=timeout, check=check)


def adb(*args: str, timeout: int = 60) -> str:
    return run(["adb", *args], timeout=timeout, check=False).stdout


def norm(value) -> str:
    text = unicodedata.normalize("NFD", str(value))
    text = "".join(c for c in text if unicodedata.category(c) != "Mn")
    return re.sub(r"\s+", " ", text.strip().lower())


def value_ok(expected, actual) -> bool:
    if expected is None:
        return True
    if isinstance(expected, list):
        return any(value_ok(item, actual) for item in expected)
    if isinstance(expected, bool):
        if isinstance(actual, bool):
            return expected == actual
        return norm(actual) in ("true", "si", "1")
    if isinstance(expected, (int, float)):
        try:
            return abs(float(actual) - float(expected)) < 1e-6
        except (TypeError, ValueError):
            return False
    return norm(expected) in norm(actual)


def parse_call(response: dict) -> tuple[str | None, dict]:
    choices = response.get("choices") or []
    if not choices:
        return None, {}
    message = choices[0].get("message") or {}
    calls = message.get("tool_calls") or []
    if not calls:
        return None, {}
    fn = calls[0].get("function") or {}
    name = fn.get("name")
    raw = fn.get("arguments") or "{}"
    if isinstance(raw, str):
        try:
            args = json.loads(raw)
        except json.JSONDecodeError:
            args = {"__raw__": raw}
    else:
        args = raw
    return name, args


def wait_health(timeout: int = 420) -> bool:
    deadline = time.time() + timeout
    while time.time() < deadline:
        try:
            with urllib.request.urlopen(f"http://127.0.0.1:{LOCAL_PORT}/health", timeout=3) as r:
                if r.status == 200:
                    return True
        except Exception:
            time.sleep(2)
    return False


def server_pid() -> str:
    out = adb("shell", "pidof llama-server || true").strip()
    return out.split()[0] if out else ""


SERVER_PROC: subprocess.Popen | None = None


def start_server(model: str, ctx: int, threads: int, extra: list[str]) -> tuple[str, float]:
    global SERVER_PROC
    adb("shell", "pkill -x llama-server || true")
    adb("shell", "rm -f /data/local/tmp/eco-llm/server.log")
    cmd = (
        f"cd {DEVICE_DIR}/bin && LD_LIBRARY_PATH=. "
        f"taskset c0 ./llama-server -m {DEVICE_MODELS}/{model} "
        f"-c {ctx} -t {threads} -np 1 -b 256 -ub 256 --jinja "
        f"--host 127.0.0.1 --port {DEVICE_PORT} --no-webui "
        + " ".join(extra)
        + " > /data/local/tmp/eco-llm/server.log 2>&1"
    )
    started = time.time()
    SERVER_PROC = subprocess.Popen(
        ["adb", "shell", cmd], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL
    )
    adb("forward", f"tcp:{LOCAL_PORT}", f"tcp:{DEVICE_PORT}")
    ok = wait_health()
    load_s = time.time() - started
    if not ok:
        print(adb("shell", "cat /data/local/tmp/eco-llm/server.log | tail -40"), file=sys.stderr)
        raise SystemExit("server did not become healthy")
    return server_pid(), load_s


def stop_server() -> None:
    adb("shell", "pkill -x llama-server || true")
    if SERVER_PROC is not None:
        try:
            SERVER_PROC.wait(timeout=10)
        except subprocess.TimeoutExpired:
            SERVER_PROC.kill()
    adb("forward", "--remove", f"tcp:{LOCAL_PORT}")


def chat(prompt: str, ctx: int, timeout: int, max_tokens: int = 384,
         tools: list[dict] | None = None) -> tuple[dict, float]:
    body = {
        "messages": [
            {
                "role": "system",
                "content": (
                    "Eres Eco, un asistente para personas con baja visión. "
                    "Usa una tool cuando la petición lo requiera; si no hace falta, responde en español."
                ),
            },
            {"role": "user", "content": prompt},
        ],
        "tools": tools if tools is not None else TOOLS,
        "tool_choice": "auto",
        "temperature": 0,
        "top_p": 1,
        "max_tokens": max_tokens,
        "chat_template_kwargs": {"enable_thinking": False},
    }
    req = urllib.request.Request(
        f"http://127.0.0.1:{LOCAL_PORT}/v1/chat/completions",
        data=json.dumps(body).encode(),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    started = time.time()
    with urllib.request.urlopen(req, timeout=timeout) as r:
        response = json.loads(r.read())
    return response, time.time() - started


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--ctx", type=int, default=4096)
    ap.add_argument("--threads", type=int, default=2)
    ap.add_argument("--timeout", type=int, default=300)
    ap.add_argument("--out", default="")
    ap.add_argument("--server-args", default="")
    ap.add_argument("--limit", type=int, default=0)
    ap.add_argument("--subset", default="", choices=["", *SUBSETS])
    args = ap.parse_args()

    active_tools = TOOLS
    active_cases = CASES
    if args.subset:
        allowed = set(SUBSETS[args.subset])
        active_tools = [t for t in TOOLS if t["function"]["name"] in allowed]
        active_cases = [c for c in CASES if c[2] is None or c[2] in allowed]
        print(f"[SUBSET] {args.subset}: {len(active_tools)} tools, {len(active_cases)} cases", flush=True)

    tag = Path(args.model).stem
    suffix = f"-{args.subset}" if args.subset else ""
    out_path = Path(args.out) if args.out else ROOT / "tools" / "llm_bench" / "results" / f"{tag}-c{args.ctx}-t{args.threads}{suffix}.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)

    pid, load_s = start_server(args.model, args.ctx, args.threads, args.server_args.split() if args.server_args else [])
    rss_kb = 0
    if pid:
        status = adb("shell", f"grep VmRSS /proc/{pid}/status || true")
        m = re.search(r"(\d+)", status)
        rss_kb = int(m.group(1)) if m else 0

    warmup_s = 0.0
    rss_warm_kb = 0
    try:
        _, warmup_s = chat("Hola", args.ctx, args.timeout, max_tokens=1, tools=active_tools)
        if pid:
            status = adb("shell", f"grep VmRSS /proc/{pid}/status || true")
            m = re.search(r"(\d+)", status)
            rss_warm_kb = int(m.group(1)) if m else 0
        print(f"[WARM] catalog prefill {warmup_s:.1f}s rss_warm={rss_warm_kb/1024:.0f}MB", flush=True)
    except Exception as exc:
        print(f"[WARN] warmup failed: {exc!r}", flush=True)

    cases = active_cases[: args.limit] if args.limit else active_cases
    results = []
    passed = 0
    for case_id, prompt, exp_name, exp_args, skill in cases:
        try:
            response, elapsed = chat(prompt, args.ctx, args.timeout, tools=active_tools)
            name, call_args = parse_call(response)
            timings = response.get("timings") or {}
            text = ((response.get("choices") or [{}])[0].get("message") or {}).get("content") or ""
            if exp_name is None:
                name_ok = name is None
                args_ok = name is None
            else:
                name_ok = name == exp_name
                args_ok = name_ok and all(k in call_args and value_ok(v, call_args[k]) for k, v in exp_args.items())
            ok = name_ok and args_ok
            passed += int(ok)
            results.append({
                "id": case_id,
                "skill": skill,
                "prompt": prompt,
                "expected": exp_name,
                "expected_args": exp_args,
                "got": name,
                "got_args": call_args,
                "text": text[:400],
                "name_ok": name_ok,
                "args_ok": args_ok,
                "ok": ok,
                "latency_ms": round(elapsed * 1000),
                "prompt_n": timings.get("prompt_n"),
                "predicted_n": timings.get("predicted_n"),
                "prompt_per_s": round(timings.get("prompt_per_second", 0), 2),
                "predicted_per_s": round(timings.get("predicted_per_second", 0), 2),
            })
            mark = "OK " if ok else "FAIL"
            print(f"[{mark}] {case_id:14s} got={name} args={json.dumps(call_args, ensure_ascii=False)} {elapsed*1000:.0f}ms", flush=True)
        except Exception as exc:  # keep the sweep alive
            results.append({"id": case_id, "prompt": prompt, "error": repr(exc), "ok": False})
            print(f"[ERR ] {case_id:14s} {exc!r}", flush=True)

    log = adb("shell", "tail -80 /data/local/tmp/eco-llm/server.log")
    stop_server()
    summary = {
        "model": args.model,
        "subset": args.subset or "full",
        "n_tools": len(active_tools),
        "ctx": args.ctx,
        "threads": args.threads,
        "load_s": round(load_s, 1),
        "warmup_s": round(warmup_s, 1),
        "rss_mb": round(rss_kb / 1024),
        "rss_warm_mb": round(rss_warm_kb / 1024),
        "score": f"{passed}/{len(cases)}",
        "accuracy": round(100 * passed / len(cases), 1),
        "results": results,
        "server_log_tail": log,
    }
    out_path.write_text(json.dumps(summary, ensure_ascii=False, indent=2))
    print(f"\n{tag}: {passed}/{len(cases)} ({100*passed/len(cases):.1f}%) load={load_s:.1f}s rss={rss_kb/1024:.0f}MB -> {out_path}")


if __name__ == "__main__":
    main()
