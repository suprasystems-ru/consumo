package ru.consumo.app.domain.model

/**
 * Pure helpers for category hierarchy calculations used by repository and tests.
 */
object Tree {
    /** Rebuilds materialized closure rows: ancestor -> descendant with distance depth. */
    fun buildClosure(nodes: List<CategoryNode>): List<Triple<Long, Long, Int>> {
        val byId = nodes.associateBy { it.id }
        val result = ArrayList<Triple<Long, Long, Int>>()
        for (node in nodes) {
            result.add(Triple(node.id, node.id, 0))
            var parentId = node.parentId
            var depth = 1
            val visited = HashSet<Long>()
            while (parentId != null) {
                if (!visited.add(parentId)) break
                val parent = byId[parentId] ?: break
                result.add(Triple(parent.id, node.id, depth))
                parentId = parent.parentId
                depth++
            }
        }
        return result
    }

    /** Returns true when candidateParent is the node itself or one of its descendants. */
    fun isSelfOrDescendant(nodes: List<CategoryNode>, nodeId: Long, candidateParentId: Long): Boolean {
        if (nodeId == candidateParentId) return true
        var current: Long? = candidateParentId
        val visited = HashSet<Long>()
        while (current != null) {
            if (current == nodeId) return true
            if (!visited.add(current)) return false
            current = nodes.firstOrNull { it.id == current }?.parentId
        }
        return false
    }

    /** Computes visual depths for ordered nodes based on parent chains. */
    fun computeDepths(nodes: List<CategoryNode>): List<CategoryNode> {
        val byId = nodes.associateBy { it.id }
        return nodes.map { node ->
            var depth = 0
            var parentId = node.parentId
            val visited = HashSet<Long>()
            while (parentId != null && visited.add(parentId)) {
                val parent = byId[parentId] ?: break
                depth++
                parentId = parent.parentId
            }
            node.copy(depth = depth)
        }
    }
}
