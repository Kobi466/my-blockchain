package dev.myblockchain.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MerkleTree {
    private static final String LEAF_PREFIX = "00:";
    private static final String INTERNAL_PREFIX = "01:";

    public static String hashLeaf(String txId) {
        return HashUtil.sha256(LEAF_PREFIX + txId);
    }

    public static String hashInternal(String left, String right) {
        return HashUtil.sha256(INTERNAL_PREFIX + left + right);
    }

    public static String calculateMerkleRoot(
        List<Transaction> transactions
    ) {
        if (transactions == null || transactions.isEmpty()) {
            return null;
        }

        List<String> hashes = new ArrayList<>();

        // 1. Hash từng transaction với domain prefix của nút lá (00:)
        for (Transaction tx : transactions) {
            hashes.add(hashLeaf(tx.getTxId()));
        }

        // 2. Build tree từ bottom lên với domain prefix của nút nội bộ (01:)
        while (hashes.size() > 1) {
            List<String> newHashes = new ArrayList<>();

            for (int i = 0; i < hashes.size(); i += 2) {
                String left = hashes.get(i);
                String right = (i + 1 < hashes.size()) ? hashes.get(i + 1) : left;
                newHashes.add(hashInternal(left, right));
            }

            hashes = newHashes;
        }
        return hashes.get(0);
    }

    public static List<MerkleProofNode> generateProof(List<Transaction> transactions, String targetTxId) {
        if(transactions == null || transactions.isEmpty() || targetTxId == null){
            return Collections.emptyList();
        }
        int index = -1;
        List<String> currentLevel = new ArrayList<>();
        for (int i = 0; i < transactions.size(); i++) {
            String txId = transactions.get(i).getTxId();
            currentLevel.add(hashLeaf(txId));
            if(txId.equals(targetTxId)){
                index = i;
            }
        }

        if(index == -1){
            return Collections.emptyList();
        }

        List<MerkleProofNode> proof = new ArrayList<>();
        while(currentLevel.size()>1){
            int pairIndex;
            MerkleProofNode.NodePosition position;  
            if(index % 2 == 0){
                pairIndex = (index + 1) < currentLevel.size() ? index + 1 : index;
                position = MerkleProofNode.NodePosition.RIGHT;
            } else {
                pairIndex = index - 1;
                position = MerkleProofNode.NodePosition.LEFT;
            }
            proof.add(new MerkleProofNode(currentLevel.get(pairIndex), position));
            List<String> nextLevel = new ArrayList<>();
            for(int i = 0; i < currentLevel.size(); i += 2){
                String left = currentLevel.get(i);
                String right = (i + 1 < currentLevel.size()) ? currentLevel.get(i + 1) : left;
                nextLevel.add(hashInternal(left, right));
            }
            currentLevel = nextLevel;
            index /= 2;
        }
        return proof;
    }

    public static boolean verifyProof(String txId
        , List<MerkleProofNode> proof
        , String merkleRoot){
        
        if(txId == null || proof == null || merkleRoot == null){
            return false;
        }

        String computedHash = hashLeaf(txId);
        for(MerkleProofNode node: proof){
            if (node == null || node.hash() == null || node.position() == null) {
                return false;
            }
            if(node.position() == MerkleProofNode.NodePosition.LEFT){
                computedHash = hashInternal(node.hash(), computedHash);
            } else {
                computedHash = hashInternal(computedHash, node.hash());
            }
        }
        return computedHash.equals(merkleRoot);
    }
}
