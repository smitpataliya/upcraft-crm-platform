package com.upcraft.crm.master.dto.response;

import java.util.List;

/**
 * One list definition as the screens show it.
 *
 * @param code the list code, for example INQUIRY_STATUS
 * @param name the list name
 * @param categoryRequired true when every item must carry a workflow category
 * @param categories the categories an item may carry; empty for lists without categories
 * @param supportsColor true when items may have a colour
 * @param pageCode the page whose Write right maintains the list
 * @param sortOrder the order of the list on the screen
 */
public record MasterTypeResponseDTO(String code, String name, boolean categoryRequired, List<String> categories,
        boolean supportsColor, String pageCode, int sortOrder) {
}
