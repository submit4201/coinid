from mediapipe.tasks.python.genai import converter
config = converter.ConversionConfig(
    input_ckpt="./",                   # Directory containing model.safetensors
    ckpt_format="safetensors",
    model_type="GEMMA_2B",             # Choose GEMMA_2B or the matching Gemma architecture
    backend="cpu",                     # CPU targeting for mobile compatibility
    output_dir="./output/",
    vocab_model_file="./tokenizer.json"
)
converter.convert_checkpoint(config)