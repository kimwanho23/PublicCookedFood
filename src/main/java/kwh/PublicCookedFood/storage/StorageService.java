package kwh.PublicCookedFood.storage;

import org.springframework.web.multipart.MultipartFile;

public interface StorageService {

    StoredResource store(MultipartFile file, StorageCategory category);

    /**
     * @return 파일(과 원본 사본)이 삭제됐거나 이미 없으면 true, 저장소 오류로 삭제하지 못했으면 false.
     *         false인 경우 호출자는 메타데이터를 남겨 다시 시도해야 한다.
     */
    boolean delete(StorageCategory category, String savedFilename);
}
