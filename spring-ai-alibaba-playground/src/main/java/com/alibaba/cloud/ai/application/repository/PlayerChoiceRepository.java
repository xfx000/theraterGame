/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.alibaba.cloud.ai.application.repository;

import com.alibaba.cloud.ai.application.entity.game.PlayerChoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 玩家选择记录仓库
 * 
 * @author AI Assistant
 */
@Repository
public interface PlayerChoiceRepository extends JpaRepository<PlayerChoice, Long> {

	/**
	 * 查询某会话的所有选择，按顺序排序
	 */
	List<PlayerChoice> findBySessionIdOrderByChoiceOrderAsc(String sessionId);

	/**
	 * 查询某会话的最后一次选择
	 */
	Optional<PlayerChoice> findTopBySessionIdOrderByChoiceOrderDesc(String sessionId);

	/**
	 * 查询某会话的选择总数
	 */
	long countBySessionId(String sessionId);

	/**
	 * 删除某会话的所有选择记录（用于重置游戏）
	 */
	void deleteBySessionId(String sessionId);
}

