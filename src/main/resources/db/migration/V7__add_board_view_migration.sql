-- Redis 조회수 증가분을 DB로 옮길 때 게시글별 반영 여부를 기록한다.
-- (migration_id, board_id) 기본 키로 같은 이관을 다시 실행해도 증가분이 한 번만 더해진다.
CREATE TABLE `board_view_migration` (
  `migration_id` varchar(64) COLLATE utf8mb4_general_ci NOT NULL,
  `board_id` bigint NOT NULL,
  `delta` bigint NOT NULL,
  `applied_at` datetime(6) NOT NULL,
  PRIMARY KEY (`migration_id`, `board_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
