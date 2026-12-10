import random, numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.svm import LinearSVC
from sklearn.metrics.pairwise import cosine_similarity
from train_router import BASE, augment, features

random.seed(7)

NATURAL = [
("¿qué hora es?","time_now"),("dime la fecha de hoy","time_now"),("qué día es hoy","time_now"),
("qué puedes hacer","help"),("ayuda","help"),
("abre los ajustes","open"),("abre las métricas","open"),("vuelve al inicio","open"),
("repite","repeat_last"),("qué dijiste","repeat_last"),
("sube el volumen","volume_control"),("silencia el teléfono","volume_control"),
("cuánta batería tengo","battery_status"),("está cargando","battery_status"),
("cómo está el sistema","system_status"),
("cómo está el clima","weather"),("va a llover","weather"),("clima en medellín","weather"),
("dime las noticias","news"),("noticias de colombia","news"),
("recuérdame tomar agua en 10 minutos","reminder"),("avísame en 5 minutos","reminder"),
("ponme una alarma a las 6 y media","reminder_clock"),("despiértame mañana a las 7","reminder_clock"),
("qué recordatorios tengo","reminder_list"),("borra el recordatorio de tomar agua","reminder_cancel"),
("prende la linterna","torch"),("apaga el flash","torch"),
("activa manos libres","hands_free"),("deja de escuchar","hands_free"),
("¿este billete cuánto es?","inspect_money"),("este billete es de veinte","inspect_money"),
("vamos a contar billetes","count_start"),("agrega este billete","count_add"),
("termina el conteo","count_stop"),("cuánto llevo contado","count_total"),
("abre la billetera con 100 mil","wallet_open"),("gasté 12 mil en el almuerzo","expense_add"),
("cuánto he gastado hoy","expense_total"),("qué compré hoy","expense_list"),
("cuánto me queda de efectivo","wallet_summary"),("reinicia la billetera","wallet_reset"),
("¿cuánto es 20 mil por 3?","math"),("sácame el 20 por ciento de 50 mil","percent"),
("me devuelven de 50 mil si vale 32 mil","change"),
("hola, cómo estás","chat"),("cuéntame un chiste","chat"),
("pon música","unknown"),("abre whatsapp","unknown"),("llama a mi mamá","unknown"),
]

def make_data():
    X,y=[],[]
    for label, phrases in BASE.items():
        for p in phrases:
            for v in augment(p):
                X.append(v); y.append(label)
    return X,y

X,y=make_data()
vec=TfidfVectorizer(analyzer=features,lowercase=False,preprocessor=None,tokenizer=None,min_df=1,max_features=12000)
Xv=vec.fit_transform(X)
Xte=vec.transform([t for t,_ in NATURAL]); yte=[e for _,e in NATURAL]

def report(name,pred):
    acc=sum(a==b for a,b in zip(pred,yte))/len(yte)
    print(f"{name:20s} {acc:.3f}")
    errs=[(t,e,p) for (t,e),p in zip(NATURAL,pred) if e!=p]
    for t,e,p in errs[:12]:
        print(f"  ERR {t!r} -> {p} (exp {e})")

for C in (4.0,1.0,0.5):
    clf=LogisticRegression(max_iter=3000,class_weight="balanced",C=C).fit(Xv,y)
    report(f"logreg C={C}",clf.predict(Xte))
for C in (1.0,0.5):
    clf=LinearSVC(class_weight="balanced",C=C).fit(Xv,y)
    report(f"svc C={C}",clf.predict(Xte))

classes=list(BASE)
cent=np.vstack([np.asarray(Xv[np.array(y)==c].mean(axis=0)) for c in classes])
sims=cosine_similarity(Xte,cent)
report("centroid",[classes[i] for i in sims.argmax(1)])
