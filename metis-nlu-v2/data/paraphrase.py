"""Offline GPU inference on authored prompts only. Candidates require review."""
import hashlib

import torch
from transformers import AutoModelForSeq2SeqLM, AutoTokenizer

from .schema import LOCAL, save

PROMPTS = {
    "CHECK_TASKS": ["Which tasks are still pending?", "What do I have to finish today?", "Show me my unfinished tasks.", "What is on my to do list?", "What tasks are due tomorrow?"],
    "CHECK_CALENDAR": ["Do I have any meetings today?", "When is my next appointment?", "What's on my calendar tomorrow?", "What is my schedule for today?", "Am I free this evening?"],
    "WHAT_SHOULD_I_DO": ["Which task should I do first?", "What should I work on next?", "What should I do with my free time?", "Can you suggest a task for me?"],
    "PLAN_DAY": ["Help me plan my day.", "How can I organize my day?", "Please make a schedule for tomorrow."],
    "CHECK_MEMORY": ["What do you remember about my project?", "Can you find my notes on the meeting?"],
    "UNKNOWN": ["How are you doing today?", "Please don't delete anything.", "I already called.", "I finished the work yesterday.", "Did I set an alarm?", "Can you tell me a joke?", "What is your favorite food?", "What is the weather like today?"],
    "PROJECT_STATUS": ["How is the project going?", "What's the latest update on the project?"],
    "PERSON_COMMITMENTS": ["What promises did I make to my brother?", "What do I owe my sister?"],
}


@torch.inference_mode()
def main():
    folder = LOCAL / "flan"
    with (folder / "model.safetensors").open("rb") as f:
        assert hashlib.file_digest(f, "sha256").hexdigest() == "495fa51e204676f1a857a9fc13c4c89f3f5ba9f480b898cebca02add25e6d749"
    tok = AutoTokenizer.from_pretrained(folder, local_files_only=True)
    model = AutoModelForSeq2SeqLM.from_pretrained(folder, local_files_only=True).eval().cuda()
    torch.manual_seed(2026)
    inputs = [(label, text) for label, texts in PROMPTS.items() for text in texts]
    candidates = []
    for prefix in ("Paraphrase the following question: ", "Rephrase: ", "Write a similar sentence: "):
        batch = tok([prefix + t for _, t in inputs], return_tensors="pt", padding=True).to("cuda")
        out = model.generate(**batch, max_new_tokens=25, num_return_sequences=6,
                             do_sample=True, top_p=.94, temperature=.86)
        for i, t in enumerate(tok.batch_decode(out, skip_special_tokens=True)):
            label, prompt = inputs[i//6]
            if len(t.split()) >= 4 and t.casefold() != prompt.casefold():
                candidates.append(dict(intent=label, original=prompt, text=t.strip()))
    save(LOCAL / "gpu_candidates.jsonl", candidates)
    print(torch.cuda.get_device_name(), len(candidates))


if __name__ == "__main__":
    main()
