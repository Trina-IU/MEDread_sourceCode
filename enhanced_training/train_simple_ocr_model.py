#!/usr/bin/env python3
"""
Simplified TensorFlow OCR Training Script
Trains a simpler handwriting recognition model compatible with Android
"""

import tensorflow as tf
import pandas as pd
import numpy as np
from pathlib import Path
import json
import cv2
import os
from sklearn.model_selection import train_test_split

class SimpleOCRModelTrainer:
    """Trains a simplified OCR model compatible with Android"""

    def __init__(self, config_path: str):
        with open(config_path, 'r') as f:
            self.config = json.load(f)

        self.model = None
        self.vocabulary = None

    def load_vocabulary(self, vocab_path: str):
        """Load vocabulary from file"""
        with open(vocab_path, 'r', encoding='utf-8') as f:
            vocab_data = json.load(f)
        self.vocabulary = vocab_data["characters"]
        print(f"Loaded vocabulary with {len(self.vocabulary)} characters")

    def create_simple_model(self):
        """Create a simple CNN model compatible with Android"""
        # Input layer
        input_layer = tf.keras.layers.Input(shape=self.config["model_config"]["input_shape"])

        # Convolutional layers
        x = tf.keras.layers.Conv2D(32, (3, 3), activation='relu', padding='same')(input_layer)
        x = tf.keras.layers.MaxPooling2D((2, 2))(x)

        x = tf.keras.layers.Conv2D(64, (3, 3), activation='relu', padding='same')(x)
        x = tf.keras.layers.MaxPooling2D((2, 2))(x)

        x = tf.keras.layers.Conv2D(128, (3, 3), activation='relu', padding='same')(x)
        x = tf.keras.layers.MaxPooling2D((2, 2))(x)

        # Global average pooling instead of LSTM
        x = tf.keras.layers.GlobalAveragePooling2D()(x)
        
        # Dense layers
        x = tf.keras.layers.Dense(256, activation='relu')(x)
        x = tf.keras.layers.Dropout(0.5)(x)
        x = tf.keras.layers.Dense(128, activation='relu')(x)
        x = tf.keras.layers.Dropout(0.3)(x)

        # Output layer - single character prediction
        output = tf.keras.layers.Dense(len(self.vocabulary), activation='softmax')(x)

        self.model = tf.keras.Model(inputs=input_layer, outputs=output)

        # Compile model
        self.model.compile(
            optimizer=tf.keras.optimizers.Adam(learning_rate=self.config["training_params"]["learning_rate"]),
            loss='sparse_categorical_crossentropy',
            metrics=['accuracy']
        )

        print("Simple model created successfully")
        self.model.summary()

    def load_and_preprocess_data(self, csv_path: str):
        """Load and preprocess data from CSV"""
        df = pd.read_csv(csv_path)
        
        images = []
        labels = []
        
        for idx, row in df.iterrows():
            img_path = row['image_path']
            label = row['corrected_text']
            
            # Try multiple path variations
            possible_paths = [
                img_path,
                os.path.join("..", img_path),
                os.path.join("..", "..", img_path),
                os.path.abspath(img_path)
            ]
            
            img = None
            for path in possible_paths:
                if os.path.exists(path):
                    img = cv2.imread(path, cv2.IMREAD_GRAYSCALE)
                    if img is not None:
                        break
            
            if img is None:
                print(f"WARNING: Could not load image: {img_path}")
                continue
                
            # Preprocessing
            img = cv2.equalizeHist(img)
            _, img = cv2.threshold(img, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)
            img = cv2.resize(img, (self.config["model_config"]["input_shape"][1], self.config["model_config"]["input_shape"][0]))
            img = img.astype(np.float32) / 255.0
            img = np.expand_dims(img, axis=-1)
            images.append(img)
            
            # For simplicity, use the first character of the label
            if label and len(label) > 0:
                char_idx = self.char_to_index(label[0])
                labels.append(char_idx)
            else:
                labels.append(0)  # Default to first character
        
        return np.array(images), np.array(labels)

    def char_to_index(self, char):
        """Convert character to vocabulary index"""
        char_to_idx = {c: i for i, c in enumerate(self.vocabulary)}
        return char_to_idx.get(char, 0)

    def train(self, train_csv: str, val_csv: str):
        """Train the model"""
        # Load data
        train_images, train_labels = self.load_and_preprocess_data(train_csv)
        val_images, val_labels = self.load_and_preprocess_data(val_csv)
        
        if len(train_images) == 0 or len(val_images) == 0:
            raise ValueError("No training data could be loaded")
        
        print(f"Training with {len(train_images)} samples, validating with {len(val_images)} samples")
        
        # Callbacks
        callbacks = [
            tf.keras.callbacks.EarlyStopping(patience=10, restore_best_weights=True),
            tf.keras.callbacks.ModelCheckpoint('best_simple_model.h5', save_best_only=True),
            tf.keras.callbacks.ReduceLROnPlateau(factor=0.5, patience=5)
        ]

        # Train model
        history = self.model.fit(
            train_images, train_labels,
            validation_data=(val_images, val_labels),
            epochs=self.config["training_params"]["epochs"],
            batch_size=self.config["training_params"]["batch_size"],
            callbacks=callbacks,
            verbose=1
        )

        return history

    def convert_to_tflite(self, output_path: str):
        """Convert trained model to TensorFlow Lite"""
        converter = tf.lite.TFLiteConverter.from_keras_model(self.model)
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        # Use only built-in ops for better Android compatibility
        converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS]
        
        tflite_model = converter.convert()
        with open(output_path, 'wb') as f:
            f.write(tflite_model)
        print(f"Simple model converted to TensorFlow Lite: {output_path}")

def main():
    """Main training function"""
    trainer = SimpleOCRModelTrainer("enhanced_training/training_config.json")
    trainer.load_vocabulary("medread_integration/medread_flexible_vocabulary.json")
    trainer.create_simple_model()

    # Train model
    history = trainer.train(
        "enhanced_training/training/training_data.csv",
        "enhanced_training/validation/validation_data.csv"
    )

    # Convert to TensorFlow Lite
    trainer.convert_to_tflite("enhanced_training/simple_handwriting_model.tflite")

    print("Simple model training completed successfully!")

if __name__ == "__main__":
    main()

