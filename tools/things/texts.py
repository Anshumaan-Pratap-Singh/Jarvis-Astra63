import onnxruntime as ort,numpy as np
from tokenizers import Tokenizer
T=Tokenizer.from_file('clip/tokenizer.json').compile(); so=ort.SessionOptions(); so.intra_op_num_threads=1; S=ort.InferenceSession('clip/text_model_quantized.onnx',so)
def emb(t):
    o=0
    for x in (f'a 3D model of a {t}',f'a photo of a {t}'):
        ids=np.array([T.encode(x).ids],'int64'); f={n.name:(ids if 'ids' in n.name else np.ones_like(ids)) for n in S.get_inputs()}; r=[x for x in S.run(None,f) if x.ndim==2][0][0]; o=o+r/np.linalg.norm(r)
    return o/np.linalg.norm(o)
