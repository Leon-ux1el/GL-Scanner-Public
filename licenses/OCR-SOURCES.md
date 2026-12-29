# OCR assets

Recognizer: Metrika Labs PP-OCRv6 Medium Cyrillic ONNX, Apache-2.0.
https://huggingface.co/metrika-labs/PP-OCRv6_medium_rec_cyrillic_onnx
Repository revision at retrieval: 22f843a21bf4be6cd94c7ab22e75f8bd88f21ff3 (restored for S008; model SHA-256 matches original manifest)
The published model supports clear Russian handwriting and printed Cyrillic. Recognition is not guaranteed for illegible cursive. Original author NOTICE is included.

Detector: ch_PP-OCRv4_det_infer.onnx from rapidocr_onnxruntime 1.4.4 wheel, declared Apache-2.0 (RapidAI/RapidOCR; PaddleOCR lineage). The application implements detection and preprocessing directly and does not bundle the Python package.
https://github.com/RapidAI/RapidOCR
https://github.com/PaddlePaddle/PaddleOCR

Runtime: Microsoft ONNX Runtime 1.23.2 Android, MIT license. The local AAR retains Java code and ARM64 JNI libraries; other ABIs are omitted without changing retained code.
https://onnxruntime.ai/
https://github.com/microsoft/onnxruntime

Text PDF font: DejaVu Sans; full font license included. Font is embedded for reliable Cyrillic rendering.

Hashes and exact model sizes: OCR-MODELS.json.
