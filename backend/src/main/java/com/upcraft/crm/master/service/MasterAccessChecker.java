package com.upcraft.crm.master.service;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ForbiddenException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.iam.access.AccessGuard;
import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.master.repository.MasterTypeRepository;

/**
 * Decides who may maintain a list. A list belongs to one page of the role matrix (named in the list definition), so
 * the page cannot be written into an annotation; this checker looks it up and asks the same access guard that
 * {@code @RequiresAccess} uses. Reading a list is open to every signed-in member (labels only), so dropdowns work on
 * every screen.
 */
@Component
public class MasterAccessChecker {

    private final MasterTypeRepository masterTypeRepository;
    private final AccessGuard accessGuard;

    /**
     * Creates the checker.
     *
     * @param masterTypeRepository reads the page of a list
     * @param accessGuard the shared access decision
     */
    public MasterAccessChecker(MasterTypeRepository masterTypeRepository, AccessGuard accessGuard) {
        this.masterTypeRepository = masterTypeRepository;
        this.accessGuard = accessGuard;
    }

    /**
     * Refuses the caller unless their role may write the page that guards the list.
     *
     * @param typeCode the list
     * @throws NotFoundException when the list does not exist
     * @throws ForbiddenException when the caller may not maintain the list
     */
    public void requireWrite(String typeCode) {
        String pageCode = masterTypeRepository.findById(typeCode)
                .orElseThrow(() -> new NotFoundException(ErrorCode.MASTER_TYPE_NOT_FOUND,
                        "No such list. type=" + typeCode))
                .getPageCode();
        if (!accessGuard.isAllowed(pageCode, AccessLevel.WRITE.name())) {
            throw new ForbiddenException(ErrorCode.ACCESS_DENIED,
                    "List maintenance refused. type=" + typeCode + ", page=" + pageCode);
        }
    }
}
