package com.example.QLPT.Funsion.Login.UpdateInfor;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.LocalDate;

@Data
public class UpdateInforDTO {
    // Các trường cập nhật cho bảng User
    @Size(max = 255) @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.NAME, message = com.example.QLPT.Config.InputRules.NAME_MSG)
    private String fullName;
    @Size(max = 255) @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.PHONE, message = com.example.QLPT.Config.InputRules.PHONE_MSG)
    private String phoneNumber;
    @Size(max = 255) @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.CCCD, message = com.example.QLPT.Config.InputRules.CCCD_MSG)
    private String identityNumber;
    @Size(max = 255) @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.URL, message = com.example.QLPT.Config.InputRules.URL_MSG)
    private String avatarUrl;

    // Các trường cập nhật bổ sung cho bảng TenantProfile
    @jakarta.validation.constraints.Past(message = "Ngày sinh phải là ngày trong quá khứ")
    private LocalDate dateOfBirth; // Định dạng gửi lên: "YYYY-MM-DD" (VD: "2004-10-11")
    @Size(max = 255)
    private String hometown;
    @Size(max = 255)
    private String occupation;
}