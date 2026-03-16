CREATE TABLE `board_featured` (
  `board_id` bigint NOT NULL,
  `status` varchar(20) COLLATE utf8mb4_general_ci NOT NULL,
  `source` varchar(20) COLLATE utf8mb4_general_ci NOT NULL,
  `featured_at` datetime(6) NOT NULL,
  `unfeatured_at` datetime(6) DEFAULT NULL,
  `selected_like_threshold` int DEFAULT NULL,
  `selected_by_account_id` bigint DEFAULT NULL,
  `reason` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL,
  `regTime` datetime(6) DEFAULT NULL,
  `updateTime` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`board_id`),
  KEY `idx_board_featured_status_featured_at` (`status`,`featured_at`),
  KEY `idx_board_featured_source` (`source`),
  KEY `idx_board_featured_selected_by` (`selected_by_account_id`),
  CONSTRAINT `fk_board_featured_board` FOREIGN KEY (`board_id`) REFERENCES `board` (`id`),
  CONSTRAINT `fk_board_featured_selected_by` FOREIGN KEY (`selected_by_account_id`) REFERENCES `accounts` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT INTO `board_featured` (
  `board_id`,
  `status`,
  `source`,
  `featured_at`,
  `selected_like_threshold`,
  `reason`,
  `regTime`,
  `updateTime`
)
SELECT
  b.`id`,
  'ACTIVE',
  'AUTO_THRESHOLD',
  COALESCE(s.`updated_at`, b.`regTime`, CURRENT_TIMESTAMP(6)),
  p.`featuredLikeThreshold`,
  'legacy backfill',
  COALESCE(b.`regTime`, CURRENT_TIMESTAMP(6)),
  CURRENT_TIMESTAMP(6)
FROM `board` b
JOIN `board_stats` s ON s.`board_id` = b.`id`
JOIN (
  SELECT COALESCE(
    (SELECT bp.`featuredLikeThreshold`
     FROM `board_policy` bp
     ORDER BY bp.`id` ASC
     LIMIT 1),
    10
  ) AS `featuredLikeThreshold`
) p
WHERE b.`state` = '1'
  AND b.`is_hidden_by_report` = 0
  AND s.`total_likes` >= p.`featuredLikeThreshold`;
