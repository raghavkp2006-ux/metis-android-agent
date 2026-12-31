import json
from pathlib import Path

import torch
import transformers

if not torch.cuda.is_available() or tuple(map(int, torch.version.cuda.split("."))) < (12, 8):
    raise SystemExit("FAIL: CUDA 12.8+ required")
x = torch.arange(4, device="cuda", dtype=torch.float32).reshape(2, 2)
result = (x @ x.T).tolist()
if result != [[1, 3], [3, 13]]:
    raise SystemExit("FAIL: GPU matrix product")
gpu = torch.cuda.get_device_properties(0)
report = dict(gpu=gpu.name, MiB=gpu.total_memory // 2**20, cuda=torch.version.cuda,
              torch=torch.__version__, transformers=transformers.__version__, product=result)
Path("local").mkdir(exist_ok=True)
Path("local/gpu.json").write_text(json.dumps(report, indent=2))
print(report)
