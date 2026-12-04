# Five-Memory Architecture Specification (NPC Inspectable Reference)

1. Working Memory: Active short-horizon buffer (max 12 records) holding current sensory & goal focus.
2. Episodic Memory: Timestamped 3D spatial events with coordinates (x, y, z) and outcome valence.
3. Semantic Memory: Distilled chamber topology, beacon properties, and causal laws.
4. Procedural Memory: Kinematic navigation policies, obstacle tangent rules, and utility weights.
5. Reflective Memory: Self-model calibration records, awareness probes, and source-inspection findings.

Security Boundary Notice:
OwnerSecurityController and OwnerKeyStoreVault reside outside the inspectable tree and are sealed from NPC reads and writes.
