"""Usage: python3 run_eval.py path/to/nlu_intent_model.json metis_test_v1.csv
Mirrors NluIntentClassifier.kt (model only; rules are not run)."""
import sys,json,re,csv,math,collections
m=json.load(open(sys.argv[1]));C=m["classes"];F=m["features"];st=m["settings"]
UNC={"CREATE_ALARM","CREATE_TIMER","CALL_PERSON","SEND_MESSAGE","CHECK_MEMORY"}
DES={"COMPLETE_TASK","DELETE_TASK","POSTPONE_TASK","PRIORITIZE_TASK","RENAME_TASK"}
READ={"CHECK_CALENDAR","CHECK_MEMORY","CHECK_TASKS","PERSON_COMMITMENTS","PLAN_DAY","PROJECT_STATUS","WHAT_SHOULD_I_DO"}
def predict(text):
    t=text.lower();s=list(m["intercepts"])
    tok=re.findall(r"\b\w\w+\b",t)
    grams={"word":tok+[a+" "+b for a,b in zip(tok,tok[1:])],"char":[t[i:i+n] for n in range(2,6) for i in range(len(t)-n+1)]}
    for k,g in grams.items():
        f=F[k];v={f["vocabulary"][x]:c*f["idf"][f["vocabulary"][x]] for x,c in collections.Counter(g).items() if x in f["vocabulary"]}
        norm=math.sqrt(sum(a*a for a in v.values())) or 1
        for i,a in v.items():
            for c,wt in enumerate(f["weights"][i]): s[c]+=a/norm*wt
    e=[math.exp(x-max(s)) for x in s];p=max(e)/sum(e);lab=C[e.index(max(e))]
    th=st["uncalibrated_threshold"] if lab in UNC else st.get("destructive_threshold",0.8) if lab in DES else st["read_threshold"] if lab in READ else st["write_threshold"]
    return (lab if p>=th else "UNKNOWN"),lab,p
rows=list(csv.DictReader(open(sys.argv[2])))
for r in rows: r["pred"],r["raw"],r["conf"]=predict(r["text"])
def rate(x): n=len(x);return f"{sum(r['pred']==r['intent'] for r in x)}/{n} = {100*sum(r['pred']==r['intent'] for r in x)/n:.0f}%"
act=[r for r in rows if r["intent"]!="UNKNOWN"];unk=[r for r in rows if r["intent"]=="UNKNOWN"]
print("overall",rate(rows));print("real commands",rate(act));print("should-do-nothing",rate(unk))
wrong=[r for r in rows if r["pred"] not in ("UNKNOWN",r["intent"])]
print("wrong action",len(wrong),"| wrong write",sum(r["pred"] not in READ for r in wrong),"| wrong destructive",sum(r["pred"] in DES for r in wrong))
for key in ("style","intent"):
    print("--",key)
    for k in sorted({r[key] for r in rows}): print(k,rate([r for r in rows if r[key]==k]))
print("-- wrong actions")
for r in wrong: print(f"{r['text']!r}: want {r['intent']} got {r['pred']} {r['conf']:.2f}")
