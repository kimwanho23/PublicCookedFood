-- 레시피 상세의 재료·조리 과정 조회
ALTER TABLE `Recipe_IRDNT` ADD KEY `idx_recipe_irdnt_recipe_id` (`recipe_ID`);
ALTER TABLE `Recipe_CRSE` ADD KEY `idx_recipe_crse_recipe_id` (`recipe_ID`);

-- 이미지 정리 전에 다른 곳에서 같은 이미지를 쓰는지 확인하는 조회
ALTER TABLE `accounts` ADD KEY `idx_accounts_profile_image_url` (`profileImageUrl`);
ALTER TABLE `user_recipe` ADD KEY `idx_user_recipe_thumbnail_url` (`thumbnail_url`);
ALTER TABLE `user_recipe_step` ADD KEY `idx_user_recipe_step_image_url` (`image_url`);
ALTER TABLE `user_recipe_review` ADD KEY `idx_user_recipe_review_image_url` (`image_url`);

-- 추천 스냅샷이 최근 리뷰를 집계하는 조회
ALTER TABLE `recipe_review` ADD KEY `idx_recipe_review_regtime` (`regTime`);
