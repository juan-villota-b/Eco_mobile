#!/usr/bin/env python3
"""Train Eco's text intent router and export a pure-Kotlin model.

No transformer. TF-IDF over word tokens + char 3-5 grams, logistic regression.
The Kotlin side reproduces normalize() and features() exactly.
"""
import json
from pathlib import Path
import math
import random
import re
import unicodedata
from collections import Counter

import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression

random.seed(7)

BASE = {
"time_now": [
 "qué hora es", "dime la hora", "me dice la hora", "hora actual", "qué horas son",
 "qué día es hoy", "dime la fecha de hoy", "en qué fecha estamos", "qué día estamos",
 "hoy qué fecha es", "dime el día de hoy", "qué hora tienes",
],
"help": [
 "qué puedes hacer", "ayuda", "dame ejemplos", "para qué sirves", "cómo te uso",
 "qué sabes hacer", "muéstrame lo que puedes hacer", "necesito ayuda", "cómo funciona eco",
 "qué comandos entiendes",
],
"open": [
 "abre los ajustes", "abre avanzado", "abre las métricas", "abre los chats",
 "abre la ayuda", "ve al inicio", "llévame a configuración", "abre la pantalla avanzada",
 "muéstrame las métricas", "abre el historial de chats", "vuelve al inicio",
],
"repeat_last": [
 "repite", "otra vez", "qué dijiste", "repítelo", "puedes repetir",
 "dilo otra vez", "no escuché", "repite la última respuesta", "cómo dijiste",
 "vuelve a decir eso",
],
"volume_control": [
 "sube el volumen", "baja el volumen", "silencia el teléfono", "quita el silencio",
 "pon el volumen al máximo", "baja el sonido", "sube el sonido", "activa el silencio",
 "desactiva el silencio", "volumen al mínimo", "más volumen", "menos volumen",
],
"battery_status": [
 "cuánta batería tengo", "cómo está la batería", "está cargando", "cuánto queda de batería",
 "dime el nivel de batería", "se está cargando", "batería baja", "cuánta pila queda",
 "estado de la batería", "está enchufado",
],
"system_status": [
 "cómo está el sistema", "estado del sistema", "todo está listo", "cómo va todo",
 "diagnóstico del sistema", "está funcionando la visión", "está lista la voz",
 "estado de eco", "todo funciona bien", "cómo está la aplicación",
],
"weather": [
 "cómo está el clima", "va a llover", "qué temperatura hace", "clima en bogotá",
 "clima en medellín", "cómo está el tiempo", "hace frío o calor", "va a hacer sol",
 "pronóstico del clima", "qué clima hay hoy", "temperatura actual", "va a llover hoy",
],
"news": [
 "dime las noticias", "qué pasó hoy", "últimas noticias", "noticias de colombia",
 "cuéntame las noticias", "qué hay de nuevo", "noticias de deportes", "titulares de hoy",
 "qué está pasando", "noticias de tecnología", "dame los titulares", "resumen de noticias",
],
"reminder": [
 "recuérdame tomar agua en 10 minutos", "avísame en 5 minutos", "pon un recordatorio en media hora",
 "recuérdame llamar a mi mamá en una hora", "temporizador de 15 minutos", "avísame en un rato",
 "recuérdame comprar pan en 20 minutos", "ponme un recordatorio en 2 minutos",
 "recuérdame en 30 minutos", "avísame en 10 minutos que tome la pastilla",
 "recuérdame sacar la basura en una hora", "temporizador de 5 minutos",
],
"reminder_clock": [
 "ponme una alarma a las 6", "recuérdame a las 8", "despiértame a las 5 y media",
 "avísame mañana a las 7", "recordatorio para las 4 de la tarde", "alarma a las 6 y media",
 "pon una alarma mañana temprano", "recuérdame a las 3 de la tarde", "despiértame mañana a las 6",
 "alarma para las 7 de la mañana", "recuérdame hoy a las 9", "ponme alarma a las 10",
],
"reminder_list": [
 "qué recordatorios tengo", "mis recordatorios", "qué alarmas tengo", "lista de recordatorios",
 "qué tengo pendiente", "muéstrame los recordatorios", "qué alarmas hay", "tengo alarmas",
 "cuáles son mis recordatorios", "dime los recordatorios", "qué temporizadores tengo",
],
"reminder_cancel": [
 "cancela la alarma", "borra ese recordatorio", "quita el recordatorio de agua",
 "elimina la alarma de las 6", "cancela todos los recordatorios", "borra la alarma",
 "quita eso que me ibas a recordar", "cancela el recordatorio", "elimina ese recordatorio",
 "borra los recordatorios de hoy", "quita la alarma",
],
"torch": [
 "prende la linterna", "apaga el flash", "alumbra", "enciende la linterna",
 "quita la linterna", "necesito luz", "prende el flash", "apaga la linterna",
 "pon la linterna", "apaga la luz", "enciende el flash", "alumbra el camino",
],
"hands_free": [
 "activa manos libres", "desactiva manos libres", "modo manos libres", "escucha continua",
 "deja de escuchar", "activa la escucha continua", "desactiva la escucha", "manos libres",
 "escucha sin apretar", "modo escucha", "deja el modo manos libres",
],
"inspect_money": [
 "qué billete es este", "reconoce este billete", "cuánto vale este billete",
 "mira este billete", "identifica el billete", "este billete cuánto es",
 "qué billete tengo", "de qué es este billete", "este billete es de veinte",
 "es de cincuenta mil", "dime qué billete es", "revisa este billete",
],
"count_start": [
 "vamos a contar billetes", "inicia el conteo", "empieza a contar", "quiero contar plata",
 "abre la cámara para contar", "modo conteo", "empecemos a contar", "cuenta billetes",
 "activa el conteo", "vamos a contar", "inicia el conteo de billetes",
],
"count_add": [
 "agrega este billete", "suma este billete", "cuenta este billete", "añade el billete",
 "toma este billete", "agrega el billete", "suma el billete", "cuenta este",
 "añade este billete", "agrega otro billete", "cuenta el billete",
],
"count_stop": [
 "termina el conteo", "cierra el conteo", "para de contar", "finaliza el conteo",
 "ya no cuentes más", "termina de contar", "cierra el modo conteo", "ya terminé de contar",
 "para el conteo", "acaba el conteo", "sal del conteo",
],
"count_total": [
 "cuánto llevo contado", "total del conteo", "cuántos billetes llevo", "cuánta plata conté",
 "dame el total contado", "cuánto hay en el conteo", "cuánta plata salió",
 "total contado", "cuánto llevo en total", "cuántos billetes hay", "resumen del conteo",
],
"wallet_open": [
 "abre la billetera", "empezar el día con 100 mil", "registra el efectivo inicial",
 "tengo 50 mil en el bolsillo", "abre caja con 80 mil", "abre la billetera con 100 mil",
 "empecemos el día con cien mil", "registra cien mil de efectivo", "abre la caja",
 "tengo cien mil en efectivo", "inicia la billetera con 50 mil",
],
"expense_add": [
 "gasté 10 mil en el bus", "anota una compra", "registra un gasto de 20 mil",
 "compré almuerzo por 12 mil", "apunta que pagué 5 mil", "gasté 12 mil en el almuerzo",
 "me gasté doce mil en el almuerzo", "anota que gasté 12 mil en el almuerzo",
 "compré una gaseosa por 3 mil", "pagué 8 mil de transporte", "registra la compra de 15 mil",
 "gasté 20 mil en mercado",
],
"expense_total": [
 "cuánto he gastado", "total de gastos", "gastos de hoy", "cuánto llevo gastado",
 "suma de compras del día", "cuánto gasté hoy", "total gastado", "cuánta plata he gastado",
 "cuánto se me fue hoy", "gastos del día", "cuánto llevo en gastos",
],
"expense_list": [
 "qué compré hoy", "lista de gastos", "muéstrame las compras de hoy", "qué gastos tengo",
 "dime las compras del día", "lista de compras de hoy", "qué anoté hoy",
 "muéstrame los gastos", "cuáles son los gastos de hoy", "detalle de gastos",
 "qué pagué hoy",
],
"wallet_summary": [
 "cuánto me queda", "saldo de la billetera", "cuánta plata tengo", "resumen del efectivo",
 "cuánto dinero me queda hoy", "cómo va la billetera", "cuánto me queda de efectivo",
 "cuánta plata me queda", "saldo del día", "cuánto tengo en la billetera",
 "resumen de la billetera",
],
"wallet_reset": [
 "reinicia la billetera", "borra los gastos de hoy", "empieza de cero la billetera",
 "limpia la caja", "resetea el efectivo", "borra todo lo de la billetera",
 "reinicia el día", "borra la billetera de hoy", "vuelve a cero la billetera",
 "limpia los gastos de hoy",
],
"math": [
 "cuánto es 20 mil por 3", "suma 20 mil más 30 mil", "cuánto es 5 por 8",
 "divide 100 entre 4", "resta 50 menos 20", "calcula 12 por 12",
 "multiplica 20 mil por tres", "cuánto es 100 más 50", "cuánto es 80 entre 4",
 "suma 10 mil y 5 mil", "cuánto es 7 por 6", "resta 100 menos 30",
],
"percent": [
 "el 10 por ciento de 200", "calcula el porcentaje", "cuánto es el 20% de 50 mil",
 "saca el 15 por ciento", "porcentaje de una cantidad", "el veinte por ciento de cincuenta mil",
 "cuánto es el 30 por ciento de 100 mil", "sácame el 10 por ciento de 80 mil",
 "calcula el 25 por ciento", "el 5 por ciento de 200 mil",
],
"change": [
 "cuánto me devuelven", "pagué con 50 y vale 32", "vueltas de una compra",
 "cuánto es el cambio", "si pago con 100 mil cuánto me devuelven",
 "me devuelven de 50 mil si vale 32 mil", "si le doy cien mil por algo de treinta y dos cuánto sobra",
 "cuánto me dan de vueltas", "pagué con 20 mil y vale 15 mil", "cuál es el cambio",
],
"chat": [
 "hola", "cómo estás", "buenos días", "buenas tardes", "cuéntame un chiste",
 "qué opinas de la vida", "gracias", "eres un buen asistente", "qué haces",
 "cómo te llamas", "buenas noches", "estoy cansado", "me siento solo",
],
"unknown": [
 "prende el aire acondicionado", "pon música", "llama a mi mamá", "envía un mensaje",
 "cuál es la capital de francia", "cuánto cuesta un carro", "dónde está la farmacia",
 "abre whatsapp", "traduce esto al inglés", "qué hora es en tokio",
 "cuéntame la historia de colombia", "pon una película", "sube una foto",
 "busca en internet", "cómo se hace una arepa", "dónde queda el baño",
],
}

FILLERS = ["eh", "bueno", "o sea", "pues", "vea", "mire", "digamos", "este"]
PHONETIC = [("v","b"),("b","v"),("z","s"),("c","s"),("ll","y"),("y","ll"),("j","g"),("g","j"),("h",""),("s","")]

def normalize(s):
    s = s.lower().strip()
    s = unicodedata.normalize("NFD", s)
    s = "".join(c for c in s if not unicodedata.combining(c))
    s = re.sub(r"[^a-z0-9% ]+", " ", s)
    s = re.sub(r"\s+", " ", s).strip()
    return s

def features(s):
    s = normalize(s)
    out = []
    for w in s.split():
        out.append("w:" + w)
    for n in (3, 4, 5):
        for i in range(0, max(0, len(s) - n + 1)):
            out.append(s[i:i+n])
    return out

def augment(s):
    words = normalize(s).split()
    variants = [s]
    if len(words) > 2:
        i = random.randrange(len(words))
        variants.append(" ".join(words[:i] + words[i+1:]))
        j = random.randrange(len(words) - 1)
        w2 = words[:]
        w2[j], w2[j+1] = w2[j+1], w2[j]
        variants.append(" ".join(w2))
    if len(words) > 3:
        i = random.randrange(len(words))
        variants.append(" ".join(words[:i] + [words[i]] + words[i:]))
    if len(words) > 1:
        i = random.randrange(len(words) + 1)
        variants.append(" ".join(words[:i] + [random.choice(FILLERS)] + words[i:]))
    # phonetic / typo variants
    base = normalize(s)
    for _ in range(2):
        t = base
        for a, b in random.sample(PHONETIC, k=2):
            if a in t:
                t = t.replace(a, b, 1)
        variants.append(t)
    # random char deletion
    if len(base) > 6:
        i = random.randrange(1, len(base) - 1)
        variants.append(base[:i] + base[i+1:])
    return variants

def build():
    train_base, test_base = {}, {}
    for label, phrases in BASE.items():
        shuffled = phrases[:]
        random.shuffle(shuffled)
        cut = max(1, int(len(shuffled) * 0.2))
        test_base[label] = shuffled[:cut]
        train_base[label] = shuffled[cut:]

    X, y = [], []
    for label, phrases in train_base.items():
        for p in phrases:
            for v in augment(p):
                X.append(v)
                y.append(label)

    Xt, yt = [], []
    for label, phrases in test_base.items():
        for p in phrases:
            Xt.append(p)
            yt.append(label)

    vec = TfidfVectorizer(
        analyzer=features,
        lowercase=False,
        preprocessor=None,
        tokenizer=None,
        min_df=1,
        sublinear_tf=False,
        max_features=12000,
    )
    Xv = vec.fit_transform(X)
    clf = LogisticRegression(max_iter=2000, class_weight="balanced", C=4.0)
    clf.fit(Xv, y)
    pred = clf.predict(vec.transform(Xt))
    acc = float(np.mean(pred == np.array(yt)))
    print(f"held-out clean accuracy: {acc:.3f} ({len(Xt)} phrases, {len(X)} train)")

    # full retrain for export
    X2, y2 = [], []
    for label, phrases in BASE.items():
        for p in phrases:
            for v in augment(p):
                X2.append(v)
                y2.append(label)
    asr_path = Path(__file__).with_name("asr_examples.json")
    if asr_path.exists():
        asr = json.loads(asr_path.read_text(encoding="utf-8"))
        added = 0
        for item in asr:
            text = str(item.get("text", "")).strip()
            label = str(item.get("label", "")).strip()
            if text and label in BASE:
                X2.append(text)
                y2.append(label)
                added += 1
        print(f"added {added} real ASR transcripts")
    vec2 = TfidfVectorizer(
        analyzer=features, lowercase=False, preprocessor=None, tokenizer=None,
        min_df=1, sublinear_tf=False, max_features=12000,
    )
    X2v = vec2.fit_transform(X2)
    clf2 = LogisticRegression(max_iter=2000, class_weight="balanced", C=4.0)
    clf2.fit(X2v, y2)

    vocab = {k: int(v) for k, v in vec2.vocabulary_.items()}
    idf = [round(float(x), 5) for x in vec2.idf_]
    coef = [[round(float(x), 5) for x in row] for row in clf2.coef_]
    intercept = [round(float(x), 5) for x in clf2.intercept_]
    classes = [str(c) for c in clf2.classes_]

    model = {
        "version": 1,
        "classes": classes,
        "vocab": vocab,
        "idf": idf,
        "coef": coef,
        "intercept": intercept,
    }
    out = "android/app/src/main/assets/intent_model.json"
    with open(out, "w", encoding="utf-8") as f:
        json.dump(model, f, ensure_ascii=False, separators=(",", ":"))
    print(f"wrote {out}: {len(classes)} classes, {len(vocab)} features, {len(X2)} examples")

if __name__ == "__main__":
    build()
