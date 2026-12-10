# Candidatos LLM para Eco en el Infinix X6850

**Fecha:** 2026-12-10  
**Dispositivo:** Infinix X6850 (Infinix Note 40 Pro 4G), Android 16, arm64-v8a  
**SoC:** MediaTek MT6789 / Helio G99 Ultimate — 2× Cortex-A76 2.2 GHz + 6× Cortex-A55 2.0 GHz  
**GPU:** Mali-G57 MC2 · **RAM:** 7.87 GB (zram 4.3 GB) · **Libre:** ~110 GB  
**Runtime:** llama.cpp `882eca0` compilado para `armv8.2-a+dotprod+fp16`, `-t 2`, `taskset c0` (CPU 6-7)

## Por qué este build

El primer build salió en `armv8-a` sin DOTPROD y daba 20 t/s de prefill. Con
`-DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16` el mismo modelo subió a 66 t/s
(Qwen3.5-0.8B). Sin `taskset c0`, Android puede mandar los hilos a un A55 y
perder la mitad del rendimiento. El emulador no sirve para esta medición.

## Finalistas (Q4_K_M)

| Modelo | Archivo | Tamaño | Licencia | SHA-256 |
|---|---|---:|---|---|
| LFM2.5-1.2B | `LFM2.5-1.2B-Instruct-Q4_K_M.gguf` | 698 MB | LFM Open v1.0 | `b1b3de11…b19b4f5` |
| Qwen3.5-2B | `Qwen3.5-2B-Q4_K_M.gguf` | 1.22 GB | Apache 2.0 | `aaf42c8b…14699223` |
| MiniCPM5-2B | `MiniCPM5-2B-Q4_K_M.gguf` | 1.49 GB | Apache 2.0 | `ec2d5801…6602fd` |

Script: `tools/llm_bench/fetch_candidates.sh` (reanudable + verificación SHA-256).

## Velocidad medida (llama-bench, 2 hilos A76)

| Modelo | pp512 (t/s) | tg128 (t/s) | pp2048 | tg en uso real |
|---|---:|---:|---:|---:|
| LFM2.5-1.2B | 49.0 | 17.7 | — | ~8.8 s/turno |
| Qwen3.5-2B | 27.3 | 9.0 | 24.4 | ~5.8 s/turno |
| MiniCPM5-2B | 23.4 | 8.9 | — | ~6.0 s/turno |

**t2 vs t4 vs t6 (Qwen3.5-2B):** pp512 27.3 / 31.1 / 34.9 t/s; tg128 8.24 /
8.71 / 8.52 t/s. Más hilos ayudan al prefill (+14–28%) y casi nada al decode
(+3–6%), a costa de calor y contención de CPU.

## Test de tools (20 casos en español, catálogo real de 29 tools)

Cada caso mide nombre de tool y argumentos exactos. `name` cuenta solo la
elección de tool; el fallo de "12 mil" → 12 es un problema de unidades
monetarias, no de selección.

| Modelo | Contexto | Tools | Exacto | Tool correcta | Warmup catálogo | Mediana | p90 | RSS |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| **Qwen3.5-2B** | 4096 | 29 | **19/20** | **20/20** | 79.2 s | 5.8 s | 11.6 s | 2.58 GB |
| **Qwen3.5-2B** | 2048 | 10 | **8/10** | **10/10** | 37.3 s | 5.6 s | 8.6 s | 2.54 GB |
| MiniCPM5-2B | 4096 | 29 | 16/20 | 19/20 | 127.8 s | 6.0 s | 15.5 s | 2.72 GB |
| LFM2.5-1.2B | 4096 | 29 | 12/20 | 15/20 | 60.5 s | 8.8 s | 11.0 s | 1.47 GB |

### Fallos que importan

- **"mil" monetario:** los tres modelos interpretan "12 mil" como 12, 50 o
  500.000. No es un problema del LLM; se corrige con el parser determinístico
  de `SpanishNumbers` antes de ejecutar la tool.
- **LFM2.5:** confundió `expense_total` con `count_total`, `inspect_money` con
  `battery_status`, y no llamó `torch` ni `count_start`. Es el más rápido y
  liviano, pero el menos confiable con 29 tools.
- **MiniCPM5-2B:** falló `reminder` (usó `reminder_clock` con hora 0), el
  operador de `math` y el monto de `change`. Su BFCL alto no se tradujo en
  esta prueba con prompts reales.
- **Qwen3.5-2B:** selección perfecta de tool en las 20 pruebas; único fallo
  exacto fue el monto con "mil" en `change`.

## Recomendación

**Qwen3.5-2B** es el candidato para Eco:

1. 20/20 en selección de tool y 19/20 en argumentos con el catálogo completo.
2. Apache 2.0, template nativo de tool calling y parser en llama.cpp.
3. 9 t/s de decode y ~5.8 s por turno caliente; usable para voz.
4. 2.5 GB RSS: entra en 8 GB, pero es el límite. Cerrar apps y usar 2048 de
   contexto en el día a día.

**Configuración óptima:**

```text
voz → Vosk → router TF-IDF (31 clases, <5 ms)
  ├─ confianza alta y tool crítica → ejecución determinística (sin LLM)
  └─ confianza baja / chat → LLM con solo la skill elegida (6–10 tools)
        → validar args con el parser determinístico → ejecutar
```

- Pasar 6–10 tools, no 29: el catálogo completo son 2.252 tokens y 79 s de
  prefill; la skill de billetera son ~1.000 tokens y 37 s (2048).
- Precalentar el prompt de la skill en segundo plano al abrir la app o al
  detectar la intención, para que el primer turno no pague el prefill.
- `-t 2` para uso normal (UI fluida); `-t 4` solo si se prioriza el warmup.
- El dinero, la hora, el conteo y los recordatorios siguen siendo
  determinísticos. El LLM no decide montos ni ejecuta acciones críticas.

## Reproducir

```bash
bash tools/llm_bench/fetch_candidates.sh
python3 tools/llm_bench/run_device.py --model Qwen3.5-2B-Q4_K_M.gguf --ctx 4096 --threads 2
python3 tools/llm_bench/run_device.py --model Qwen3.5-2B-Q4_K_M.gguf --ctx 2048 --threads 2 --subset wallet
```

Resultados crudos: `tools/llm_bench/results/*.json`.
