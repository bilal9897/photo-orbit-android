# Photo Orbit — Android beta 1.3
Native Android organizer created for Bilal Salmani. It is inspired by the MIT-licensed project from Ashish Sukralia and Divy Kairoth. This is a native implementation, not the original Claude-dependent desktop runtime.

## Features in this beta
- Gallery/video indexing using MediaStore, with Android 14+ selected-media support.
- Neutral brushed steel and translucent gradient glass dashboard, geometrically projected 3D photo sphere with up to 168 tiles, drag rotation, pinch zoom, 10 live smart-folder destinations and individual photos flying to matching category cards during scans.
- Default bundled TinyCLIP 39M Smart AI (separate quantized vision/text encoders using ONNX Runtime 1.22, precomputed category prompt embeddings). Fast mode retains MobileNet v1 LiteRT. Optional Ultra mode downloads pinned SigLIP 2 vision, text and tokenizer files (412 MB) with SHA-256 validation, progress, cancel, and removal. English OCR via Tesseract4Android and Android face detection remain local. Face detection does **not** recognize identities or automatically group the same person.
- AI image-text retrieval using local byte-quantized embeddings, AI tag/filename/OCR text search, smart albums and manual custom album assignments. Database migration keeps earlier labels, hashes and vault copies; changing engines re-indexes matching media.
- SHA-256 duplicates, dHash/mean-color/ratio similar-image suggestions, blur estimates and candidate keepers. Review-only until Android confirms trash actions; no automatic deletion.
- AES-GCM encrypted local vault **copies**, gated by device credential for the vault interface, plus restore. Originals remain. Never rely on this beta as the only copy.
- Export sorted copies via the Storage Access Framework. No ads, account, or API key. Internet permission is required only for optional public model downloads; inference, indexes and search operate offline.

## Build
Install JDK 17, Android SDK platform 36, and Gradle 8.10.2 (or open this directory in Android Studio). If you cloned the GitHub source, run `bash fetch-models.sh` and `python3 -m pip install onnx==1.17.0 numpy` then `bash fetch-ai-models.sh` first. The optional SigLIP 2 model is downloaded from the in-app AI Models page. The packaged test APK includes TinyCLIP already. Then run `gradle :app:assembleDebug` or select Build APK. For Play, use a separately managed upload key and make a signed release AAB; never use the debug key.

The delivered APK was compiled using Android SDK build tools 36 / JDK 17 / D8 / AAPT2, aligned and verified with apksigner. Version 1.3 is a signed arm64-v8a test APK for the user's Android phone. Desktop CPU inference was executed for both ONNX model pairs; Java BPE tokens compared with reference tokenizers for seven English/Hindi queries. Android performance and installation still require a real device test. No emulator or physical Android device was available; test installation, permissions, model performance, OCR, vault restore, and Android trash before release. Source was compiled with Java 17.

## Known limitations
- Natural-language search returns the closest 150 ranked photos with embeddings from the selected model; no exact correctness guarantee. Re-index unchanged files when changing mode. Fast mode has label/OCR search only.
- English OCR; accuracy varies by lighting/image quality.
- Video classification uses a preview, not every frame, with videos grouped under Videos.
- Face detection, no face recognition/identity embedding. Vision-language encoders match images to prompts but do not generate descriptions or converse. Custom semantic category rules are not implemented; manual naming remains.
- Scans run while the app is active, pause on leaving, and reuse indexed files. Not persistent WorkManager background scans.
- Similarity and sharpness are heuristics, never deletion directives. Candidate comparison is bounded for performance.
- Vault key is app-local; removing the app destroys copies. Restore and actual phone behavior need testing. Device credential gates interface, not a separate hardware-authenticated key policy.

## Third-party credits and notices
- Original desktop project: https://github.com/sukralia/claude-photo-sorter (MIT; full upstream LICENSE preserved).
- MobileNet v1 quantized pretrained model, official TensorFlow distribution (https://github.com/tensorflow/models/blob/master/research/slim/nets/mobilenet_v1.md); LiteRT 1.4.1 notice included.
- Tesseract4Android 4.9.0 and tessdata_fast English model, Apache-2.0 notices in assets; https://github.com/adaptech-cz/Tesseract4Android and https://github.com/tesseract-ocr/tessdata_fast.

- TinyCLIP weights and code MIT; ONNX community conversion pinned and patched for CPU patch-embedding Conv compatibility. Optional Google SigLIP 2 Apache-2.0. ONNX Runtime MIT. See assets/ai/licenses/NOTICE.txt and full notices.
