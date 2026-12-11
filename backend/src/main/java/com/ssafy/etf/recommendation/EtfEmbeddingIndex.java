package com.ssafy.etf.recommendation;

/**
 * 저장된 ETF 임베딩을 메모리에 올려 둔다 (ADR 0024).
 */
public class EtfEmbeddingIndex {

	/** 길이를 1로 맞춘 새 배열. 코사인 유사도를 내적으로 구하려고 미리 맞춘다 */
	static float[] normalize(float[] vector) {
		double sum = 0;
		for (float value : vector) {
			sum += (double)value * value;
		}
		double norm = Math.sqrt(sum);
		float[] unit = new float[vector.length];
		for (int i = 0; i < vector.length; i++) {
			unit[i] = (float)(vector[i] / norm);
		}
		return unit;
	}
}
