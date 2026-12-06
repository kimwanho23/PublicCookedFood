package kwh.PublicCookedFood.board.service;

/**
 * 이미지 행이 DELETED로 표시되어 파일 삭제가 필요하다는 이벤트. 커밋 후에만 처리된다.
 */
public record ImageDeletionRequestedEvent(Long imageId) {
}
