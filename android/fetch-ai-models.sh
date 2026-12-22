#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
# Python >=3.9 with onnx==1.17.0 and numpy is required.
python3 -c 'import onnx,numpy; assert onnx.__version__=="1.17.0"'
TMP=$(mktemp -d);trap 'rm -rf "$TMP"' EXIT
DEST=app/src/main/assets/ai/smart
mkdir -p "$DEST"
BASE=https://huggingface.co/onnx-community/TinyCLIP-ViT-39M-16-Text-19M-YFCC15M-ONNX/resolve/3db5c5bb7947742868eaa7aa12ea4649f9d4f082
curl -fL --retry 2 "$BASE/onnx/model_int8.onnx" -o "$TMP/full.onnx"
echo "e37ffdc95688b005de45d8c1241697a4f95e325a129ea5e1ab45b2ddaf65c047  $TMP/full.onnx" | sha256sum -c -
curl -fL --retry 2 "$BASE/tokenizer.json" -o "$DEST/tokenizer.json"
echo "6d9109cc838977f3ca94a379eec36aecc7c807e1785cd729660ca2fc0171fb35  $DEST/tokenizer.json" | sha256sum -c -
python3 - "$TMP" "$DEST" <<'PY'
import sys,onnx,numpy as np
from pathlib import Path
from onnx import helper,numpy_helper,TensorProto
tmp,dest=map(Path,sys.argv[1:])
onnx.utils.extract_model(str(tmp/'full.onnx'),str(tmp/'vision.onnx'),['pixel_values'],['image_embeds'])
onnx.utils.extract_model(str(tmp/'full.onnx'),str(dest/'text.onnx'),['input_ids','attention_mask'],['text_embeds'])
m=onnx.load(str(tmp/'vision.onnx'))
initial={v.name:v for v in m.graph.initializer}
nodes=[]
for n in m.graph.node:
    if n.op_type!='ConvInteger':
        nodes.append(n);continue
    x,w,xz,wz=n.input
    a=n.name+'__f32_'
    wt=numpy_helper.to_array(initial[w]).astype(np.float32)-numpy_helper.to_array(initial[wz]).astype(np.float32)
    m.graph.initializer.append(numpy_helper.from_array(wt,a+'weights'))
    nodes.extend([helper.make_node('Cast',[x],[a+'x'],to=TensorProto.FLOAT),helper.make_node('Cast',[xz],[a+'xz'],to=TensorProto.FLOAT),helper.make_node('Sub',[a+'x',a+'xz'],[a+'centered']),helper.make_node('Conv',[a+'centered',a+'weights'],[a+'conv'],name=a+'Conv',**{att.name:helper.get_attribute_value(att) for att in n.attribute}),helper.make_node('Cast',[a+'conv'],list(n.output),to=TensorProto.INT32)])
m.graph.ClearField('node');m.graph.node.extend(nodes)
used={i for n in nodes for i in n.input};init=[v for v in m.graph.initializer if v.name in used]
m.graph.ClearField('initializer');m.graph.initializer.extend(init)
onnx.checker.check_model(m);onnx.save(m,str(dest/'vision.onnx'))
PY
echo "5cfae69f1427c0e156183a4876ebe702122dbe838cef8731e3148d0ee6701303  $DEST/vision.onnx" | sha256sum -c -
echo "b7389ae55aa1407d4ea75f274ca0395bfd4010fa3865d106fa09e88d1aa7045b  $DEST/text.onnx" | sha256sum -c -
echo "Smart AI assets ready; the Ultra pack is downloaded inside the app."
