package sweetie.evaware.api.utils.pve;

import java.util.*;

/** Bounded walking search: no mining, building, flying or drops larger than one block. */
public final class GridPathfinder {
    public record Cell(int x, int y, int z) {
        public double distance(Cell other) { return Math.abs(x - other.x) + Math.abs(z - other.z) + Math.abs(y - other.y) * 1.4; }
    }
    public interface Space {
        boolean stand(Cell cell);
        boolean clear(Cell cell);
    }
    private record Entry(Cell cell, double score) {}
    public static List<Cell> find(Space space, Cell start, Cell goal, int limit) {
        PriorityQueue<Entry> open = new PriorityQueue<>(Comparator.comparingDouble(Entry::score));
        Map<Cell, Double> cost = new HashMap<>();
        Map<Cell, Cell> parent = new HashMap<>();
        Set<Cell> closed = new HashSet<>();
        open.add(new Entry(start, start.distance(goal)));
        cost.put(start, 0d);
        int[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!open.isEmpty() && closed.size() < limit) {
            Cell current = open.remove().cell;
            if (!closed.add(current)) continue;
            if (current.equals(goal)) {
                List<Cell> path = new ArrayList<>();
                while (!current.equals(start)) { path.add(current); current = parent.get(current); }
                Collections.reverse(path);
                return path;
            }
            for (int[] offset : offsets) {
                for (int dy : new int[]{0, 1, -1}) {
                    Cell next = new Cell(current.x + offset[0], current.y + dy, current.z + offset[1]);
                    if (Math.abs(next.x - start.x) > 16 || Math.abs(next.z - start.z) > 16 || Math.abs(next.y - start.y) > 8
                            || closed.contains(next) || !space.stand(next)) continue;
                    if (dy > 0 && !space.clear(new Cell(current.x, current.y + 2, current.z))) continue;
                    if (dy < 0 && !space.clear(new Cell(next.x, current.y + 1, next.z))) continue;
                    double nextCost = cost.get(current) + 1 + Math.abs(dy) * .4;
                    if (nextCost < cost.getOrDefault(next, Double.POSITIVE_INFINITY)) {
                        cost.put(next, nextCost); parent.put(next, current);
                        open.add(new Entry(next, nextCost + next.distance(goal)));
                    }
                    break;
                }
            }
        }
        return List.of();
    }
}
