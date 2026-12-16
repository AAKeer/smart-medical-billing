package cn.edu.hebeu.smbp.vo.m6;

import cn.edu.hebeu.smbp.entity.MedicalCard;
import cn.edu.hebeu.smbp.entity.MedicalCardTxn;
import java.util.List;

public record MyCardVO(MedicalCard card, List<MedicalCardTxn> transactions) {}
